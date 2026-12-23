const KEY = "gymguide.session";

export class ApiError extends Error {
  constructor(status, code, message, fields) {
    super(message);
    this.status = status;
    this.code = code;
    this.fields = fields || {};
  }
}

export const session = {
  read() {
    try {
      const s = JSON.parse(localStorage.getItem(KEY));
      if (!s || !s.token || new Date(s.expiresAt) <= new Date()) return null;
      return s;
    } catch {
      return null;
    }
  },
  get token() {
    return this.read()?.token || null;
  },
  save(auth) {
    localStorage.setItem(KEY, JSON.stringify({ token: auth.token, expiresAt: auth.expiresAt, username: auth.username }));
  },
  clear() {
    localStorage.removeItem(KEY);
  },
};

let onUnauthorized = () => {};
export function setUnauthorizedHandler(fn) {
  onUnauthorized = fn;
}

export async function api(path, { method = "GET", body } = {}) {
  const headers = { Accept: "application/json" };
  const token = session.token;
  if (token) headers.Authorization = `Bearer ${token}`;
  const isForm = body instanceof FormData;
  if (body !== undefined && !isForm) headers["Content-Type"] = "application/json";

  let res;
  try {
    res = await fetch(`/api${path}`, { method, headers, body: body === undefined ? undefined : isForm ? body : JSON.stringify(body) });
  } catch {
    throw new ApiError(0, "network", "Can't reach the server. Check your connection.");
  }
  if (res.status === 204) return null;
  let data = null;
  const text = await res.text();
  if (text) {
    try {
      data = JSON.parse(text);
    } catch {
      data = null;
    }
  }
  if (!res.ok) {
    if (res.status === 401 && token && !path.startsWith("/auth/")) {
      session.clear();
      onUnauthorized();
    }
    let message = data?.message || "Something went wrong. Please try again.";
    if (res.status === 429) {
      const wait = Number(res.headers.get("Retry-After"));
      if (wait) message += ` Try again in ${wait >= 120 ? Math.ceil(wait / 60) + " minutes" : wait + " seconds"}.`;
    }
    throw new ApiError(res.status, data?.code || "error", message, data?.fields);
  }
  return data;
}

let catalogPromise = null;
export function catalog() {
  if (!catalogPromise) {
    catalogPromise = api("/catalog").then((c) => {
      c.byId = Object.fromEntries(c.exercises.map((e) => [e.id, e]));
      c.equipmentById = Object.fromEntries(c.equipment.map((e) => [e.id, e]));
      return c;
    }).catch((e) => {
      catalogPromise = null;
      throw e;
    });
  }
  return catalogPromise;
}


let customPromise = null;
const photoUrls = new Map();

/** Map of exerciseId -> the signed-in user's customization. */
export function customizations() {
  if (!customPromise) {
    customPromise = api("/custom").then((list) => new Map(list.map((c) => [c.exerciseId, c]))).catch((e) => {
      customPromise = null;
      throw e;
    });
  }
  return customPromise;
}

export async function storeCustomization(view) {
  const map = await customizations();
  const empty = !view || (!view.updatedAt && !view.photos?.length);
  if (empty) map.delete(view.exerciseId);
  else map.set(view.exerciseId, view);
}

/** Private photos need the bearer token, so they are fetched and shown as blob URLs. */
export function photoUrl(id) {
  if (!photoUrls.has(id)) {
    const p = fetch(`/api/custom/photos/${id}`, { headers: { Authorization: `Bearer ${session.token}` } })
      .then((r) => (r.ok ? r.blob() : Promise.reject(new Error("photo"))))
      .then((b) => URL.createObjectURL(b))
      .catch((e) => {
        photoUrls.delete(id);
        throw e;
      });
    photoUrls.set(id, p);
  }
  return photoUrls.get(id);
}

export function forgetPhoto(id) {
  photoUrls.get(id)?.then((u) => URL.revokeObjectURL(u)).catch(() => {});
  photoUrls.delete(id);
}

export function clearUserCaches() {
  customPromise = null;
  for (const id of [...photoUrls.keys()]) forgetPhoto(id);
}
