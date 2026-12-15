// Same-origin JSON calls to /svc/... (nginx forwards them to the services).

export class HttpError extends Error {
  constructor(status, path, body) {
    const detail = body && (body.error || body.message);
    super(
      status === 0
        ? `could not reach ${path}`
        : `HTTP ${status} from ${path}` + (detail ? ` (${detail})` : ''),
    );
    this.status = status;
    this.path = path;
    this.body = body;
  }
}

export async function call(method, path, { token, body } = {}) {
  const headers = { Accept: 'application/json' };
  if (body !== undefined) headers['Content-Type'] = 'application/json';
  if (token) headers.Authorization = `Bearer ${token}`;

  let res;
  try {
    res = await fetch(path, {
      method,
      headers,
      body: body !== undefined ? JSON.stringify(body) : undefined,
    });
  } catch {
    throw new HttpError(0, path, null);
  }

  let data = null;
  const text = await res.text();
  if (text) {
    try {
      data = JSON.parse(text);
    } catch {
      data = null;
    }
  }
  if (!res.ok) throw new HttpError(res.status, path, data);
  return data;
}
