import type { AuthResponse } from "./types";

/** API client with in-memory access tokens and shared cookie refresh. */

const CSRF_HEADER = { "X-Requested-With": "whitecat" };

export class ApiError extends Error {
  readonly status: number;
  readonly code: string;
  readonly fieldErrors: Record<string, string>;

  constructor(status: number, code: string, message: string, fieldErrors: Record<string, string> = {}) {
    super(message);
    this.name = "ApiError";
    this.status = status;
    this.code = code;
    this.fieldErrors = fieldErrors;
  }
}

type SessionListener = (session: AuthResponse | null) => void;

let accessToken: string | null = null;
let sessionScope: string | null = null;
let sessionRevision = 0;
let scopeRevision = 0;

function scopeOf(session: AuthResponse | null): string | null {
  return session ? `${session.me.user.id}:${session.me.organization.id}:${session.me.role}` : null;
}
const listeners = new Set<SessionListener>();

export function onSessionChange(listener: SessionListener): () => void {
  listeners.add(listener);
  return () => {
    listeners.delete(listener);
  };
}

export function setSession(session: AuthResponse | null): void {
  sessionRevision += 1;
  accessToken = session?.accessToken ?? null;
  const nextScope = scopeOf(session);
  if (sessionScope !== nextScope) scopeRevision += 1;
  sessionScope = nextScope;
  listeners.forEach((listener) => listener(session));
}

let inflightRefresh: Promise<AuthResponse | null> | null = null;
let inflightRefreshRevision = -1;

/** Concurrent callers share the same refresh request. */
export function refreshSession(): Promise<AuthResponse | null> {
  const revision = sessionRevision;
  if (inflightRefresh && inflightRefreshRevision !== revision) {
    // Wait for the previous cookie rotation to finish, then refresh the current session.
    return inflightRefresh.then(() => sessionRevision === revision ? refreshSession() : null);
  }
  if (!inflightRefresh) {
    inflightRefreshRevision = revision;
    inflightRefresh = (async () => {
      try {
        // Another tab may have rotated the cookie. Retry once.
        for (let attempt = 0; attempt < 2; attempt++) {
          if (sessionRevision !== revision) return null;
          const response = await fetch("/api/auth/refresh", {
            method: "POST",
            headers: CSRF_HEADER,
            credentials: "same-origin",
            redirect: "error",
            cache: "no-store",
          });
          if (sessionRevision !== revision) return null;
          if (response.ok) {
            const session = (await response.json()) as AuthResponse;
            if (sessionRevision !== revision) return null;
            setSession(session);
            return session;
          }
          if (response.status !== 401) return null;
          if (attempt === 1) break;
          await new Promise((resolve) => setTimeout(resolve, 250));
        }
        if (sessionRevision === revision) setSession(null);
        return null;
      } catch {
        // Preserve the session on network failures.
        return null;
      } finally {
        inflightRefresh = null;
      }
    })();
  }
  return inflightRefresh;
}

export type Query = Record<string, string | number | boolean | null | undefined>;

export interface RequestOptions {
  method?: "GET" | "POST" | "PUT" | "PATCH" | "DELETE";
  body?: unknown;
  query?: Query;
  /** false for public endpoints (login, register, invitation lookup): no token, no refresh-on-401 */
  auth?: boolean;
  signal?: AbortSignal;
}

export function buildUrl(path: string, query?: Query): string {
  if (!query) return path;
  const queryStart = path.indexOf("?");
  const base = queryStart === -1 ? path : path.slice(0, queryStart);
  const params = new URLSearchParams(queryStart === -1 ? "" : path.slice(queryStart + 1));
  for (const [key, value] of Object.entries(query)) {
    if (value !== undefined && value !== null && value !== "") {
      params.set(key, String(value));
    }
  }
  const qs = params.toString();
  return qs ? `${base}?${qs}` : base;
}

function send(path: string, options: RequestOptions, auth: boolean): Promise<Response> {
  // Only local API paths may receive session credentials.
  const url = new URL(path, "https://whitecat.invalid");
  if (!path.startsWith("/api/") || path.includes("\\") || url.origin !== "https://whitecat.invalid"
      || !url.pathname.startsWith("/api/") || url.hash) {
    throw new ApiError(400, "INVALID_API_PATH", "Invalid API path");
  }
  const headers: Record<string, string> = { Accept: "application/json", ...CSRF_HEADER };
  if (options.body !== undefined) headers["Content-Type"] = "application/json";
  if (auth && accessToken) headers.Authorization = `Bearer ${accessToken}`;
  return fetch(buildUrl(path, options.query), {
    method: options.method ?? "GET",
    headers,
    body: options.body !== undefined ? JSON.stringify(options.body) : undefined,
    credentials: "same-origin",
    redirect: "error",
    cache: "no-store",
    signal: options.signal,
  });
}

async function toApiError(response: Response): Promise<ApiError> {
  try {
    const body = (await response.json()) as {
      code?: string;
      detail?: string;
      title?: string;
      errors?: Record<string, string>;
    };
    return new ApiError(
      response.status,
      body.code ?? "ERROR",
      body.detail ?? body.title ?? `Request failed (${response.status})`,
      body.errors ?? {},
    );
  } catch {
    return new ApiError(response.status, "ERROR", `Request failed (${response.status})`);
  }
}

export async function request<T>(path: string, options: RequestOptions = {}): Promise<T> {
  options.signal?.throwIfAborted();
  const auth = options.auth ?? true;
  const originalScope = sessionScope;
  const originalRevision = scopeRevision;
  const ensureScope = () => {
    options.signal?.throwIfAborted();
    if (auth && originalRevision !== scopeRevision) {
      throw new ApiError(409, "SESSION_CHANGED", "Your workspace or permissions changed. Try again.");
    }
  };

  const sentToken = accessToken;
  let response = await send(path, options, auth);
  options.signal?.throwIfAborted();
  if (response.status === 401 && auth) {
    ensureScope();
    // A slower 401 can arrive after another request has already refreshed the token.
    if (accessToken && accessToken !== sentToken) {
      response = await send(path, options, auth);
    } else {
      const refreshed = await refreshSession();
      options.signal?.throwIfAborted();
      if (refreshed) {
        ensureScope();
        if (originalScope !== scopeOf(refreshed)) {
          throw new ApiError(409, "SESSION_CHANGED", "Your workspace or permissions changed. Try again.");
        }
        response = await send(path, options, auth);
      }
    }
  }
  // Do not surface error details from a workspace that is no longer active.
  if (!response.ok) {
    const error = await toApiError(response);
    options.signal?.throwIfAborted();
    if (auth && originalRevision !== scopeRevision && response.status === 401 && sessionScope === null) {
      throw new ApiError(401, "UNAUTHENTICATED", "Your session has expired. Sign in again.");
    }
    ensureScope();
    throw error;
  }
  ensureScope();
  if (response.status === 204) {
    return undefined as T;
  }
  const data = (await response.json()) as T;
  ensureScope();
  return data;
}

export const api = {
  get: <T>(path: string, query?: Query, signal?: AbortSignal) => request<T>(path, { query, signal }),
  post: <T>(path: string, body?: unknown, options?: Pick<RequestOptions, "auth">) =>
    request<T>(path, { method: "POST", body: body ?? {}, ...options }),
  put: <T>(path: string, body: unknown) => request<T>(path, { method: "PUT", body }),
  patch: <T>(path: string, body: unknown) => request<T>(path, { method: "PATCH", body }),
  delete: <T = void>(path: string) => request<T>(path, { method: "DELETE" }),
};

export function describeError(error: unknown): string {
  if (error instanceof ApiError) return error.message;
  if (error instanceof Error) return error.message;
  return "Something went wrong";
}
