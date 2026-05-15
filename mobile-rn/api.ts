export async function apiGet(
  base: string,
  path: string,
  authToken?: string,
  isCookie?: boolean
) {
  const headers: Record<string, string> = { Accept: "application/json" };
  if (authToken) {
    if (isCookie) headers["Cookie"] = authToken;        // PHPSESSID=...
    else headers["Authorization"] = `Bearer ${authToken}`;
  }
  const res = await fetch(`${base.replace(/\/$/, "")}/${path.replace(/^\//, "")}`, {
    method: "GET",
    headers,
  });
  const text = await res.text();
  try { return JSON.parse(text); } catch { return { raw:text } }
}
