import type { AuthResponse } from "./types";

/**
 * Thin fetch client for the Spring Boot API (proxied under /api by Next.js).
 *
 * - The short-lived access token lives only in memory (never localStorage), so XSS cannot steal a
 *   long-lived credential. The refresh token is an HttpOnly cookie the browser sends on its own.
 * - A 401 triggers exactly one refresh (single-flight across concurrent requests) and one retry.
 * - Errors are normalised into ApiError, including per-field validation messages.
 */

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
const listeners = new Set<SessionListener>();

export function onSessionChange(listener: SessionListener): () => void {
  listeners.add(listener);
  return () => {
    listeners.delete(listener);
  };
}

export function setSession(session: AuthResponse | null): void {
  accessToken = session?.accessToken ?? null;
  listeners.forEach((listener) => listener(session));
}

let inflightRefresh: Promise<AuthResponse | null> | null = null;

/** Exchanges the refresh cookie for a new session. Concurrent callers share one network request. */
export function refreshSession(): Promise<AuthResponse | null> {
  if (!inflightRefresh) {
    inflightRefresh = (async () => {
      try {
        // A second browser tab may rotate the cookie at the same moment and win the race, which makes this
        // attempt fail with 401 although the browser now holds a valid cookie. One retry picks that up.
        for (let attempt = 0; attempt < 2; attempt++) {
          const response = await fetch("/api/auth/refresh", {
            method: "POST",
            headers: CSRF_HEADER,
            credentials: "same-origin",
            cache: "no-store",
          });
          if (response.ok) {
            const session = (await response.json()) as AuthResponse;
            setSession(session);
            return session;
          }
          if (response.status !== 401 || attempt === 1) break;
          await new Promise((resolve) => setTimeout(resolve, 250));
        }
        setSession(null);
        return null;
      } catch {
        // network failure: do not sign the user out because the server was briefly unreachable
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
  const params = new URLSearchParams();
  for (const [key, value] of Object.entries(query)) {
    if (value !== undefined && value !== null && value !== "") {
      params.set(key, String(value));
    }
  }
  const qs = params.toString();
  return qs ? `${path}?${qs}` : path;
}

function send(path: string, options: RequestOptions, auth: boolean): Promise<Response> {
  const headers: Record<string, string> = { Accept: "application/json", ...CSRF_HEADER };
  if (options.body !== undefined) headers["Content-Type"] = "application/json";
  if (auth && accessToken) headers.Authorization = `Bearer ${accessToken}`;
  return fetch(buildUrl(path, options.query), {
    method: options.method ?? "GET",
    headers,
    body: options.body !== undefined ? JSON.stringify(options.body) : undefined,
    credentials: "same-origin",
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
  const auth = options.auth ?? true;
  let response = await send(path, options, auth);
  if (response.status === 401 && auth) {
    const refreshed = await refreshSession();
    if (refreshed) {
      response = await send(path, options, auth);
    }
  }
  if (!response.ok) {
    throw await toApiError(response);
  }
  if (response.status === 204) {
    return undefined as T;
  }
  return (await response.json()) as T;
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
