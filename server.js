require('dotenv').config();
const express = require('express');
const fs = require('fs');
const path = require('path');
const Database = require('better-sqlite3');
const { GoogleGenAI, ThinkingLevel } = require('@google/genai');

const app = express();
const PORT = 8080;

const ai = new GoogleGenAI({ apiKey: process.env.GEMINI_API_KEY });

app.use(express.json());
app.use(express.static('public'));

// ---------- SQLite database ----------
const dbPath = path.join(__dirname, 'hardware.db');
if (!fs.existsSync(dbPath)) {
    console.error("ERROR: hardware.db not found! Run 'node build-db.js' first.");
    process.exit(1);
}
const db = new Database(dbPath, { readonly: true });
console.log("Database opened.");

const searchStmt = db.prepare(`
    SELECT p.category AS category, p.name AS fullName, p.specs AS specs
    FROM products_fts
    JOIN products p ON p.id = products_fts.rowid
    WHERE products_fts MATCH ?
    ORDER BY bm25(products_fts, 10.0, 2.0, 1.0)
    LIMIT ?
`);

// ---------- Retrieval: pick the most relevant records for a question ----------
const STOPWORDS = new Set(['the', 'a', 'an', 'is', 'are', 'of', 'for', 'and', 'or', 'to', 'in', 'on', 'with', 'what', 'which', 'how', 'much', 'many', 'does', 'do', 'can', 'could', 'will', 'would', 'run', 'play', 'i', 'my', 'me', 'best', 'good', 'vs', 'than', 'this', 'that', 'it', 'be', 'have', 'has', 'about', 'tell', 'show', 'compare', 'between']);

function findRelevant(query, limit = 15) {
    const terms = (query.toLowerCase().match(/[a-z0-9]+/g) || [])
        .filter(w => !STOPWORDS.has(w) && w.length > 1);
    if (!terms.length) return [];

    const quoted = terms.map(t => `"${t}"*`);
    // Try "all words match" first, then fall back to "any word matches"
    for (const joiner of [' AND ', ' OR ']) {
        try {
            const rows = searchStmt.all(quoted.join(joiner), limit);
            if (rows.length) return rows;
        } catch (e) {
            console.error('Search error:', e.message);
        }
    }
    return [];
}

// ---------- Helper: fetch with timeout using AbortController ----------
async function fetchWithTimeout(url, options = {}, timeoutMs = 4000) {
    const controller = new AbortController();
    const timeout = setTimeout(() => controller.abort(), timeoutMs);
    try {
        const response = await fetch(url, { ...options, signal: controller.signal });
        clearTimeout(timeout);
        return response;
    } catch (error) {
        clearTimeout(timeout);
        throw error;
    }
}

// ---------- Steam lookup: game system requirements ----------
function extractGameName(query) {
    // Best case: "... run Cyberpunk 2077?" / "... play Elden Ring at 1080p?"
    const m = query.match(/\b(?:run|running|play|playing)\s+(.+?)[?.!]*$/i);
    if (m) {
        const name = m[1]
            .split(/\s+(?:at|on|with|using|in|@)\s+|\s+\d{3,4}p\b|\s+4k\b/i)[0]
            .trim();
        if (name) return name;
    }
    // Fallback: strip hardware words and filler, keep the rest
    return query
        .replace(/\b(can|could|will|would|my|pc|computer|laptop|run|play|game|steam|requirements?|system|specs?|minimum|recommended|for|does|do|i|the|a|an|is|what|are|of|on|at|to|how|well|ryzen|rtx|gtx|rx|intel|core|radeon|nvidia|amd|super|ti|xt|xtx|\d+x3d|\d{4,5}[a-z]{0,2}|and)\b/gi, ' ')
        .replace(/[?!.,]/g, ' ')
        .replace(/\s+/g, ' ')
        .trim();
}

async function steamLookup(query) {
    const term = extractGameName(query);
    if (!term) return null;
    console.log(`Searching Steam for game: "${term}"`);

    try {
        const searchRes = await fetchWithTimeout(`https://store.steampowered.com/api/storesearch/?term=${encodeURIComponent(term)}&cc=us&l=en`, {}, 4000);
        const search = await searchRes.json();
        const top = search.items && search.items[0];
        if (!top) return null;

        const detailsRes = await fetchWithTimeout(`https://store.steampowered.com/api/appdetails?appids=${top.id}&cc=us&l=en`, {}, 4000);
        const details = await detailsRes.json();
        const app = details[top.id];
        if (!app || !app.success) return null;

        const clean = html => (html || '')
            .replace(/<br\s*\/?>/gi, '\n')
            .replace(/<[^>]+>/g, '')
            .replace(/&nbsp;/g, ' ')
            .trim();
        const req = app.data.pc_requirements || {};
        return `[Steam] ${app.data.name}\nMinimum:\n${clean(req.minimum)}\n\nRecommended:\n${clean(req.recommended)}`;
    } catch (e) {
        console.error('Steam lookup failed or timed out:', e.message);
        return null;   // Fail gracefully without crashing the app
    }
}

// ---------- Caches (repeat questions come back instantly) ----------
const answerCache = new Map();
const steamCache = new Map();

async function steamLookupCached(query) {
    const key = query.toLowerCase().trim();
    if (steamCache.has(key)) return steamCache.get(key);
    const result = await steamLookup(query);
    if (result) steamCache.set(key, result);
    return result;
}

// ---------- API route ----------
app.post('/api/ask-hardware', async (req, res) => {
    const { query } = req.body;
    if (!query) return res.status(400).json({ error: "Query is required" });

    const key = query.toLowerCase().trim().replace(/\s+/g, ' ');
    if (answerCache.has(key)) {
        console.log('Cache hit');
        return res.json({ answer: answerCache.get(key) });
    }

    const t0 = Date.now();
    const matches = findRelevant(query, 10);   // 10 records instead of 15 = less for Gemini to read
    const t1 = Date.now();
    const wantsSteam = /\b(steam|game|games|run|play|fps|requirements?)\b/i.test(query);
    const steamInfo = wantsSteam ? await steamLookupCached(query) : null;
    const t2 = Date.now();

    if (!matches.length && !steamInfo) {
        return res.json({ answer: "I couldn't find any matching products in the database. Try including a part name or model number." });
    }

    const context = [
        ...matches.map(r => `[${r.category}] ${r.fullName}\n${r.specs}`),
        ...(steamInfo ? [steamInfo] : [])
    ].join('\n\n');

    const contents = `Here are the most relevant entries from the local hardware dataset and Steam:\n\n${context}\n\nQuestion: ${query}`;
    const config = {
        systemInstruction: "You are an expert PC hardware assistant inside a website. You answer using the provided BuildCores OpenDB dataset entries and Steam system requirements. Only use facts present in the entries; if they don't contain the answer, say so. Keep answers concise.",
        temperature: 0.1,
        thinkingConfig: { thinkingLevel: ThinkingLevel.LOW },   // less "thinking" = much faster
        httpOptions: { timeout: 30000 }                          // give up on any single call after 30s
    };

    for (let attempt = 1; attempt <= 4; attempt++) {
        try {
            const response = await ai.models.generateContent({
                model: 'gemini-3.8-flash',
                contents,
                config
            });
            const t3 = Date.now();
            console.log(`Timing: search ${t1 - t0}ms, steam ${t2 - t1}ms, gemini ${t3 - t2}ms (attempt ${attempt})`);

            if (answerCache.size > 200) answerCache.delete(answerCache.keys().next().value);
            answerCache.set(key, response.text);
            return res.json({ answer: response.text });
        } catch (error) {
            const retryable = error.status === 503 || error.status === 429;
            console.error(`Gemini API Error (attempt ${attempt}):`, error.status || error.name, error.message?.slice(0, 200));
            if (!retryable || attempt === 4) {
                return res.status(500).json({ error: "The AI agent is busy right now. Please try again in a moment." });
            }
            await new Promise(r => setTimeout(r, attempt * 2000));
        }
    }
});

// ---------- Autocomplete suggestions for the build form ----------
const CATEGORY_MAP = {
    cpu: 'CPU', mobo: 'Motherboard', gpu: 'GPU', ram: 'RAM',
    storage: 'Storage', psu: 'PSU', pcCase: 'PCCase', cooler: 'CPUCooler'
};

const suggestStmt = db.prepare(`
    SELECT p.name AS name
    FROM products_fts
    JOIN products p ON p.id = products_fts.rowid
    WHERE products_fts MATCH ? AND p.category = ?
    ORDER BY bm25(products_fts, 10.0, 2.0, 1.0)
    LIMIT ?
`);

app.get('/api/parts/:category', (req, res) => {
    const category = CATEGORY_MAP[req.params.category];
    if (!category) return res.status(404).json({ error: 'Unknown category' });

    const terms = (String(req.query.q || '').toLowerCase().match(/[a-z0-9]+/g) || []).slice(0, 8);
    if (!terms.length) return res.json({ results: [] });

    // every typed word must prefix-match the product NAME (not the specs)
    const match = terms.map(t => `name:"${t}"*`).join(' AND ');
    try {
        const rows = suggestStmt.all(match, category, 40);
        const seen = new Set();
        const results = [];
        for (const r of rows) {              // remove duplicate names
            if (seen.has(r.name)) continue;
            seen.add(r.name);
            results.push({ name: r.name });
            if (results.length >= 8) break;
        }
        res.json({ results });
    } catch (e) {
        console.error('Suggestion error:', e.message);
        res.json({ results: [] });
    }
});

app.listen(PORT, () => {
    console.log(`Server is running cleanly! Access your website backend at http://localhost:${PORT}`);
});