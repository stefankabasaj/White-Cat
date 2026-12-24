import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { ApiError, buildUrl, describeError, refreshSession, request, setSession } from "./api";
import type { AuthResponse } from "./types";

const session = (token: string): AuthResponse => ({
  accessToken: token,
  tokenType: "Bearer",
  expiresIn: 900,
  me: {
    user: { id: "u1", email: "a@b.co", fullName: "A B" },
    organization: { id: "o1", name: "Org", slug: "org", currency: "USD" },
    role: "OWNER",
    memberships: [],
  },
});

const json = (status: number, body?: unknown) =>
  new Response(body === undefined ? null : JSON.stringify(body), { status, headers: { "Content-Type": "application/json" } });

describe("api client", () => {
  const fetchMock = vi.fn();

  beforeEach(() => {
    fetchMock.mockReset();
    vi.stubGlobal("fetch", fetchMock);
    setSession(null);
  });
  afterEach(() => vi.unstubAllGlobals());

  it("builds query strings and skips empty values", () => {
    expect(buildUrl("/x", { q: "a b", page: 0, type: "", n: null, u: undefined })).toBe("/x?q=a+b&page=0");
    expect(buildUrl("/x")).toBe("/x");
  });

  it("merges existing query parameters and preserves false values", () => {
    expect(buildUrl("/api/companies?page=1&sort=name", { page: 2, active: false }))
      .toBe("/api/companies?page=2&sort=name&active=false");
    expect(buildUrl("/api/companies?sort=name", { q: "" }))
      .toBe("/api/companies?sort=name");
  });

  it("sends the bearer token and the CSRF header", async () => {
    setSession(session("tok-1"));
    fetchMock.mockResolvedValueOnce(json(200, { ok: true }));
    await request("/api/thing");
    const init = fetchMock.mock.calls[0]?.[1] as RequestInit;
    const headers = init.headers as Record<string, string>;
    expect(headers.Authorization).toBe("Bearer tok-1");
    expect(headers["X-Requested-With"]).toBeTruthy();
    expect(init.redirect).toBe("error");
  });

  it.each(["https://example.test/api/thing", "//example.test/api/thing", "/api/../outside", "/api/thing#fragment"])(
    "does not send credentials to invalid paths: %s", async (path) => {
      setSession(session("private"));
      await expect(request(path)).rejects.toMatchObject({ code: "INVALID_API_PATH" });
      expect(fetchMock).not.toHaveBeenCalled();
    },
  );

  it("reuses the current token when a delayed 401 arrives after refresh", async () => {
    setSession(session("old"));
    let finish!: (response: Response) => void;
    fetchMock.mockImplementationOnce(() => new Promise<Response>((resolve) => { finish = resolve; }));
    const delayed = request("/api/slow");
    fetchMock.mockResolvedValueOnce(json(401, {}))
      .mockResolvedValueOnce(json(200, session("new")))
      .mockResolvedValueOnce(json(200, { ok: true }));
    await request("/api/fast");
    fetchMock.mockResolvedValueOnce(json(200, { ok: true }));
    finish(json(401, {}));
    await expect(delayed).resolves.toEqual({ ok: true });
    expect(fetchMock.mock.calls.filter(([path]) => path === "/api/auth/refresh")).toHaveLength(1);
    expect(fetchMock.mock.calls[4]?.[1]?.headers.Authorization).toBe("Bearer new");
  });

  it("does not send a token to public endpoints", async () => {
    setSession(session("tok-1"));
    fetchMock.mockResolvedValueOnce(json(200, {}));
    await request("/api/auth/login", { method: "POST", body: {}, auth: false });
    const headers = (fetchMock.mock.calls[0]?.[1] as RequestInit).headers as Record<string, string>;
    expect(headers.Authorization).toBeUndefined();
  });

  it("refreshes once and retries when a request returns 401", async () => {
    setSession(session("old"));
    fetchMock
      .mockResolvedValueOnce(json(401, { code: "UNAUTHORIZED" }))
      .mockResolvedValueOnce(json(200, session("new")))
      .mockResolvedValueOnce(json(200, { data: 1 }));
    const result = await request<{ data: number }>("/api/thing");
    expect(result.data).toBe(1);
    expect(fetchMock.mock.calls[1]?.[0]).toBe("/api/auth/refresh");
    expect(fetchMock.mock.calls[1]?.[1]?.redirect).toBe("error");
    const retryHeaders = (fetchMock.mock.calls[2]?.[1] as RequestInit).headers as Record<string, string>;
    expect(retryHeaders.Authorization).toBe("Bearer new");
  });

  it("does not replay a write into a different organization after refresh", async () => {
    setSession(session("old"));
    const changed = session("new");
    changed.me.organization.id = "o2";
    fetchMock.mockResolvedValueOnce(json(401, {})).mockResolvedValueOnce(json(200, changed));
    await expect(request("/api/companies", { method: "POST", body: { name: "Client" } }))
      .rejects.toMatchObject({ code: "SESSION_CHANGED" });
    expect(fetchMock).toHaveBeenCalledTimes(2);
  });

  it("rejects an in-flight privileged response after a role change", async () => {
    setSession(session("owner"));
    let finish!: (response: Response) => void;
    fetchMock.mockImplementationOnce(() => new Promise<Response>((resolve) => { finish = resolve; }));
    const pending = request("/api/audit-log");
    const downgraded = session("viewer");
    downgraded.me.role = "VIEWER";
    setSession(downgraded);
    finish(json(200, { entries: ["privileged"] }));
    await expect(pending).rejects.toMatchObject({ code: "SESSION_CHANGED" });
  });

  it("does not replay a mutation after refreshing into a different role", async () => {
    setSession(session("owner"));
    const downgraded = session("viewer");
    downgraded.me.role = "VIEWER";
    fetchMock.mockResolvedValueOnce(json(401, {})).mockResolvedValueOnce(json(200, downgraded));
    await expect(request("/api/companies", { method: "POST", body: { name: "Client" } }))
      .rejects.toMatchObject({ code: "SESSION_CHANGED" });
    expect(fetchMock).toHaveBeenCalledTimes(2);
  });

  it("rejects an old response even after switching back to the original workspace", async () => {
    setSession(session("old"));
    let finish!: (response: Response) => void;
    fetchMock.mockImplementationOnce(() => new Promise<Response>((resolve) => { finish = resolve; }));
    const pending = request("/api/thing");

    const changed = session("other");
    changed.me.organization.id = "o2";
    setSession(changed);
    setSession(session("back"));
    finish(json(200, { stale: true }));

    await expect(pending).rejects.toMatchObject({ code: "SESSION_CHANGED" });
  });

  it("rejects a response if the workspace changes while parsing JSON", async () => {
    setSession(session("old"));
    let finish!: (value: unknown) => void;
    let started!: () => void;
    const parsing = new Promise<void>((resolve) => { started = resolve; });
    const response = json(200, {});
    vi.spyOn(response, "json").mockImplementation(() => {
      started();
      return new Promise((resolve) => { finish = resolve; });
    });
    fetchMock.mockResolvedValueOnce(response);
    const pending = request("/api/thing");
    await parsing;
    setSession(null);
    finish({ stale: true });

    await expect(pending).rejects.toMatchObject({ code: "SESSION_CHANGED" });
  });

  it("rejects error details from a previous workspace", async () => {
    setSession(session("old"));
    let finish!: (response: Response) => void;
    fetchMock.mockImplementationOnce(() => new Promise<Response>((resolve) => { finish = resolve; }));
    const pending = request("/api/thing");
    const changed = session("new");
    changed.me.organization.id = "o2";
    setSession(changed);
    finish(json(400, { detail: "Old workspace details" }));
    await expect(pending).rejects.toMatchObject({ code: "SESSION_CHANGED" });
  });

  it("does not send a request when its signal is already aborted", async () => {
    const controller = new AbortController();
    controller.abort();

    await expect(request("/api/thing", { signal: controller.signal })).rejects.toMatchObject({ name: "AbortError" });
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it("does not refresh an aborted request that returns 401", async () => {
    setSession(session("old"));
    const controller = new AbortController();
    let finish!: (response: Response) => void;
    fetchMock.mockImplementationOnce(() => new Promise<Response>((resolve) => { finish = resolve; }));
    const pending = request("/api/thing", { signal: controller.signal });

    controller.abort();
    finish(json(401, {}));

    await expect(pending).rejects.toMatchObject({ name: "AbortError" });
    expect(fetchMock).toHaveBeenCalledTimes(1);
  });

  it("does not replay an aborted request after a shared refresh", async () => {
    setSession(session("old"));
    const controller = new AbortController();
    let finish!: (response: Response) => void;
    let started!: () => void;
    const refreshing = new Promise<void>((resolve) => { started = resolve; });
    fetchMock.mockResolvedValueOnce(json(401, {}));
    fetchMock.mockImplementationOnce(() => {
      started();
      return new Promise<Response>((resolve) => { finish = resolve; });
    });
    const pending = request("/api/thing", { signal: controller.signal });
    await refreshing;
    controller.abort();
    finish(json(200, session("new")));

    await expect(pending).rejects.toMatchObject({ name: "AbortError" });
    expect(fetchMock).toHaveBeenCalledTimes(2);
    fetchMock.mockResolvedValueOnce(json(200, { ok: true }));
    await request("/api/another");
    expect(fetchMock.mock.calls[2]?.[1]?.headers.Authorization).toBe("Bearer new");
  });

  it("shares a single refresh between concurrent 401s", async () => {
    setSession(session("old"));
    let refreshCalls = 0;
    fetchMock.mockImplementation(async (url: string, init?: RequestInit) => {
      if (url === "/api/auth/refresh") {
        refreshCalls += 1;
        return json(200, session("new"));
      }
      const auth = (init?.headers as Record<string, string>).Authorization;
      return auth === "Bearer new" ? json(200, { ok: true }) : json(401, {});
    });
    await Promise.all([request("/api/a"), request("/api/b"), request("/api/c")]);
    expect(refreshCalls).toBe(1);
  });

  it("signs out when the refresh fails", async () => {
    setSession(session("old"));
    const listener = vi.fn();
    const { onSessionChange } = await import("./api");
    const off = onSessionChange(listener);
    fetchMock
      .mockResolvedValueOnce(json(401, {}))
      .mockResolvedValueOnce(json(401, {}))
      .mockResolvedValueOnce(json(401, {}))
      .mockResolvedValueOnce(json(401, {}));
    await expect(request("/api/thing")).rejects.toBeInstanceOf(ApiError);
    expect(listener).toHaveBeenCalledWith(null);
    off();
  });

  it("preserves the session when the refresh endpoint is unavailable", async () => {
    setSession(session("old"));
    fetchMock.mockResolvedValueOnce(json(503, {}));
    expect(await refreshSession()).toBeNull();
    fetchMock.mockResolvedValueOnce(json(200, {}));
    await request("/api/thing");
    expect(fetchMock.mock.calls[1]?.[1]?.headers.Authorization).toBe("Bearer old");
  });

  it("ignores a refresh response after the session has changed", async () => {
    setSession(session("old"));
    let finish!: (response: Response) => void;
    fetchMock.mockImplementationOnce(() => new Promise<Response>((resolve) => { finish = resolve; }));
    const refresh = refreshSession();
    setSession(session("replacement"));
    finish(json(200, session("stale")));
    expect(await refresh).toBeNull();
    fetchMock.mockResolvedValueOnce(json(200, {}));
    await request("/api/thing");
    expect(fetchMock.mock.calls[1]?.[1]?.headers.Authorization).toBe("Bearer replacement");
  });

  it("refreshes the current session after an obsolete refresh finishes", async () => {
    setSession(session("old"));
    let finish!: (response: Response) => void;
    fetchMock.mockImplementationOnce(() => new Promise<Response>((resolve) => { finish = resolve; }));
    const obsolete = refreshSession();
    setSession(session("replacement"));
    fetchMock.mockResolvedValueOnce(json(200, session("fresh")));
    const current = refreshSession();
    const concurrent = refreshSession();
    expect(fetchMock).toHaveBeenCalledTimes(1);
    finish(json(200, session("stale")));
    await expect(obsolete).resolves.toBeNull();
    await expect(current).resolves.toEqual(session("fresh"));
    await expect(concurrent).resolves.toEqual(session("fresh"));
    expect(fetchMock).toHaveBeenCalledTimes(2);
  });

  it("retries the refresh once when another tab won the rotation race", async () => {
    setSession(session("old"));
    fetchMock
      .mockResolvedValueOnce(json(401, {})) // original request
      .mockResolvedValueOnce(json(401, {})) // refresh lost the race
      .mockResolvedValueOnce(json(200, session("new"))) // retry sees the rotated cookie
      .mockResolvedValueOnce(json(200, { ok: 1 })); // original request retried
    await expect(request("/api/thing")).resolves.toEqual({ ok: 1 });
  });

  it("parses problem details and field errors into ApiError", async () => {
    fetchMock.mockResolvedValueOnce(
      json(400, { code: "VALIDATION_FAILED", detail: "Validation failed", errors: { email: "Enter a valid email address" } }),
    );
    const error = await request("/api/x", { method: "POST", body: {}, auth: false }).catch((e: unknown) => e);
    expect(error).toBeInstanceOf(ApiError);
    const apiError = error as ApiError;
    expect(apiError.status).toBe(400);
    expect(apiError.fieldErrors.email).toBe("Enter a valid email address");
    expect(describeError(apiError)).toBe("Validation failed");
  });

  it("handles 204 responses and non-JSON error bodies", async () => {
    fetchMock.mockResolvedValueOnce(new Response(null, { status: 204 }));
    await expect(request("/api/x", { method: "DELETE" })).resolves.toBeUndefined();
    fetchMock.mockResolvedValueOnce(new Response("<html>bad gateway</html>", { status: 502 }));
    await expect(request("/api/x", { auth: false })).rejects.toMatchObject({ status: 502 });
  });
});
