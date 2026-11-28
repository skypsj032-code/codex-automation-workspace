const DAY = 24 * 60 * 60 * 1000;
const REPEAT_WINDOW = 30 * 60 * 1000;
const TERMS = /^[\p{L} ]{2,36}$/u;
const CLIENT = /^[a-f0-9]{8}-[a-f0-9]{4}-4[a-f0-9]{3}-[89ab][a-f0-9]{3}-[a-f0-9]{12}$/;
const fold = value => value.replace(/\s+/gu, '').toLowerCase();

async function readVote(request) {
    const reader = request.body?.getReader();
    if (!reader) return null;
    const bytes = new Uint8Array(512);
    let size = 0;
    while (true) {
        const { value, done } = await reader.read();
        if (done) break;
        if (size + value.length > bytes.length) {
            await reader.cancel();
            return null;
        }
        bytes.set(value, size);
        size += value.length;
    }
    try {
        const { term, client } = JSON.parse(new TextDecoder().decode(bytes.subarray(0, size)));
        if (typeof term !== 'string' || typeof client !== 'string') return null;
        const label = term.trim().replace(/\s+/gu, ' ');
        const key = fold(label);
        if (TERMS.test(label) && key.length >= 2 && CLIENT.test(client)) return { key, label, client };
    } catch {}
    return null;
}

async function isPublicTitle(label, key) {
    const url = new URL('https://app.yonsei.or.kr/pro/tv_list.php');
    url.search = new URLSearchParams({ mt: '', pg: '1', key: 'S000', sw: label, list_qty: '30' });
    const reply = await fetch(url, { signal: AbortSignal.timeout(5000) });
    if (!reply.ok) throw new Error('Public catalog unavailable');
    const entries = await reply.json();
    return Array.isArray(entries) && entries.some(entry =>
        typeof entry?.title === 'string' && fold(entry.title).includes(key));
}

export default {
    async fetch(request, env, ctx) {
        const url = new URL(request.url);
        if (url.pathname !== '/v1/trends') return new Response(null, { status: 404 });
        const now = Date.now();
        if (request.method === 'GET') {
            url.search = '';
            const key = new Request(url);
            const cached = await caches.default.match(key);
            if (cached) return cached;
            const { results } = await env.DB.prepare(
                "SELECT MIN(label) AS term FROM votes WHERE seen >= ? GROUP BY term " +
                "HAVING COUNT(*) >= 3 ORDER BY COUNT(*) DESC, MAX(seen) DESC, votes.term LIMIT 10"
            ).bind(now - DAY).all();
            const response = Response.json({ terms: results.map(row => row.term) },
                { headers: { 'Cache-Control': 'public, max-age=60' } });
            ctx.waitUntil(caches.default.put(key, response.clone()));
            return response;
        }
        if (request.method !== 'POST') return new Response(null, { status: 405, headers: { Allow: 'GET, POST' } });
        if (!request.headers.get('Content-Type')?.includes('application/json')) return new Response(null, { status: 415 });
        const vote = await readVote(request);
        if (!vote) return new Response(null, { status: 400 });
        const peer = request.headers.get('CF-Connecting-IP') ?? vote.client;
        if (!(await env.VOTE_LIMIT.limit({ key: peer })).success) return new Response(null, { status: 429 });
        const known = await env.DB.prepare('SELECT label FROM votes WHERE term = ? AND seen >= ? LIMIT 1')
            .bind(vote.key, now - DAY).first();
        if (!known && !await isPublicTitle(vote.label, vote.key)) return new Response(null, { status: 202 });
        await env.DB.prepare(
            'INSERT INTO votes (term, client, label, seen) VALUES (?, ?, ?, ?) ' +
            'ON CONFLICT (term, client) DO UPDATE SET seen = excluded.seen WHERE votes.seen < ?'
        ).bind(vote.key, vote.client, known?.label ?? vote.label, now, now - REPEAT_WINDOW).run();
        return new Response(null, { status: 204 });
    },
    async scheduled(_event, env) {
        await env.DB.prepare('DELETE FROM votes WHERE seen < ?').bind(Date.now() - DAY).run();
    },
};
