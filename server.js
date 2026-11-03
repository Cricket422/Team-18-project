require('dotenv').config();
const express = require('express');
const fs = require('fs');
const path = require('path');
const Database = require('better-sqlite3');
const { GoogleGenAI } = require('@google/genai');

const app = express();
const PORT = 8080;

const ai = new GoogleGenAI({ apiKey: process.env.GEMINI_API_KEY });

// Models are tried in order: attempt 1 uses the first, attempt 2 the second, and so on.
// Override in .env with:  GEMINI_MODELS=model-one,model-two
const MODELS = (process.env.GEMINI_MODELS || 'gemini-flash-lite-latest,gemini-3-flash-preview')
    .split(',').map(s => s.trim()).filter(Boolean);
const modelFor = attempt => MODELS[(attempt - 1) % MODELS.length];

function isRetryable(error) {
    const msg = String(error.message || '').toLowerCase();
    return error.status === 503 || error.status === 504 || error.status === 429 ||
        error.name === 'AbortError' ||
        msg.includes('deadline') || msg.includes('timeout') || msg.includes('timed out');
}

app.use(express.json());
app.use(express.static('public'));

// ---------- SQLite database ----------
const dbPath = path.join(__dirname, 'hardware.db');
if (!fs.existsSync(dbPath)) {
    console.error("ERROR: hardware.db not found! Run 'node build-db.js' first.");
    process.exit(1);
}
const db = new Database(dbPath, { readonly: true });
console.log("Database opened. Models:", MODELS.join(' -> '));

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
        httpOptions: { timeout: 30000 }   // give up on any single call after 30s
    };

    for (let attempt = 1; attempt <= 4; attempt++) {
        const model = modelFor(attempt);
        try {
            const response = await ai.models.generateContent({ model, contents, config });
            const t3 = Date.now();
            console.log(`Timing: search ${t1 - t0}ms, steam ${t2 - t1}ms, gemini ${t3 - t2}ms (attempt ${attempt}, ${model})`);

            if (answerCache.size > 200) answerCache.delete(answerCache.keys().next().value);
            answerCache.set(key, response.text);
            return res.json({ answer: response.text });
        } catch (error) {
            console.error(`Gemini API Error (attempt ${attempt}, ${model}):`, error.status || error.name, error.message?.slice(0, 200));
            if (!isRetryable(error) || attempt === 4) {
                return res.status(500).json({ error: "The AI agent is busy right now. Please try again in a moment." });
            }
            await new Promise(r => setTimeout(r, attempt * 1000));
        }
    }
});

// ---------- Streaming version of the AI route ----------
app.post('/api/ask-hardware-stream', async (req, res) => {
    const { query } = req.body;
    if (!query) return res.status(400).json({ error: "Query is required" });

    res.setHeader('Content-Type', 'text/plain; charset=utf-8');
    res.setHeader('Cache-Control', 'no-cache');

    const key = query.toLowerCase().trim().replace(/\s+/g, ' ');
    if (answerCache.has(key)) {
        console.log('Cache hit');
        return res.end(answerCache.get(key));
    }

    const matches = findRelevant(query, 10);
    const wantsSteam = /\b(steam|game|games|run|play|fps|requirements?)\b/i.test(query);
    const steamInfo = wantsSteam ? await steamLookupCached(query) : null;

    if (!matches.length && !steamInfo) {
        return res.end("I couldn't find any matching products in the database. Try including a part name or model number.");
    }

    const context = [
        ...matches.map(r => `[${r.category}] ${r.fullName}\n${r.specs}`),
        ...(steamInfo ? [steamInfo] : [])
    ].join('\n\n');

    const contents = `Here are the most relevant entries from the local hardware dataset and Steam:\n\n${context}\n\nQuestion: ${query}`;
    const config = {
        systemInstruction: "You are an expert PC hardware assistant inside a website. You answer using the provided BuildCores OpenDB dataset entries and Steam system requirements. Only use facts present in the entries; if they don't contain the answer, say so. Keep answers concise.",
        temperature: 0.1,
        httpOptions: { timeout: 45000 }
    };

    const t0 = Date.now();
    let started = false;
    let full = '';

    for (let attempt = 1; attempt <= 3; attempt++) {
        const model = modelFor(attempt);
        try {
            const stream = await ai.models.generateContentStream({ model, contents, config });
            for await (const chunk of stream) {
                const text = chunk.text;
                if (text) {
                    if (!started) console.log(`First text after ${Date.now() - t0}ms (${model})`);
                    started = true;
                    full += text;
                    res.write(text);
                }
            }
            console.log(`Stream finished in ${Date.now() - t0}ms`);
            if (full) {
                if (answerCache.size > 200) answerCache.delete(answerCache.keys().next().value);
                answerCache.set(key, full);
            }
            return res.end();
        } catch (error) {
            console.error(`Gemini stream error (attempt ${attempt}, ${model}):`, error.status || error.name, error.message?.slice(0, 200));
            if (!isRetryable(error) || started || attempt === 3) {
                res.write(started
                    ? "\n\n[The answer was cut off. Please try again.]"
                    : "The AI agent is busy right now. Please try again in a moment.");
                return res.end();
            }
            await new Promise(r => setTimeout(r, attempt * 1000));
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

// ---------- Build advice: simple new build + upgrade path (streamed) ----------
const exactStmt = db.prepare(`
    SELECT p.category AS category, p.name AS fullName, p.specs AS specs
    FROM products_fts
    JOIN products p ON p.id = products_fts.rowid
    WHERE products_fts MATCH ? AND p.category = ?
    ORDER BY bm25(products_fts, 10.0, 2.0, 1.0)
    LIMIT 1
`);

function lookupPart(partKey, name) {
    if (!Object.hasOwn(CATEGORY_MAP, partKey)) return null;
    const category = CATEGORY_MAP[partKey];
    const terms = (String(name || '').toLowerCase().match(/[a-z0-9]+/g) || []).slice(0, 14);
    // try every word first, then drop leading words (usually the brand) up to twice
    for (let skip = 0; skip <= 2 && terms.length - skip >= 2; skip++) {
        const match = terms.slice(skip).map(t => `name:"${t}"`).join(' AND ');
        try {
            const row = exactStmt.get(match, category);
            if (row) return row;
        } catch (e) {
            console.error('Part lookup error:', e.message);
        }
    }
    return null;
}

async function streamAnswer(res, contents, systemInstruction) {
    res.setHeader('Content-Type', 'text/plain; charset=utf-8');
    res.setHeader('Cache-Control', 'no-cache');

    const config = {
        systemInstruction,
        temperature: 0.2,
        httpOptions: { timeout: 45000 }
    };

    const t0 = Date.now();
    let started = false;
    for (let attempt = 1; attempt <= 3; attempt++) {
        const model = modelFor(attempt);
        try {
            const stream = await ai.models.generateContentStream({ model, contents, config });
            for await (const chunk of stream) {
                const text = chunk.text;
                if (text) {
                    if (!started) console.log(`Advice: first text after ${Date.now() - t0}ms (${model})`);
                    started = true;
                    res.write(text);
                }
            }
            console.log(`Advice: finished in ${Date.now() - t0}ms`);
            return res.end();
        } catch (error) {
            console.error(`Advice stream error (attempt ${attempt}, ${model}):`, error.status || error.name, error.message?.slice(0, 200));
            if (!isRetryable(error) || started || attempt === 3) {
                res.write(started
                    ? "\n\n[The answer was cut off. Please try again.]"
                    : "The AI agent is busy right now. Please try again in a moment.");
                return res.end();
            }
            await new Promise(r => setTimeout(r, attempt * 1000));
        }
    }
}

const PLAIN_TEXT_RULE = "Write plain text only: no markdown symbols (no asterisks, hashes or backticks). Use numbered lines and short paragraphs.";

app.post('/api/build-advice', async (req, res) => {
    const { mode, purpose, budget, details, parts } = req.body || {};
    if (!['simple', 'upgrade'].includes(mode) || !purpose) {
        return res.status(400).json({ error: 'Invalid request' });
    }
    const clip = (s, n = 500) => String(s || '').slice(0, n);

    // Steam requirements only for gaming (otherwise a search could match an unrelated game)
    let steamText = '';
    if (purpose === 'Gaming' && details) {
        const games = clip(details).split(/[,\n;]+/).map(s => s.trim()).filter(s => s && s.length <= 60).slice(0, 3);
        const found = await Promise.all(games.map(g => steamLookupCached('run ' + g)));
        steamText = found.filter(Boolean).join('\n\n');
    }
    const steamBlock = steamText ? `\nSteam system requirements for the games mentioned:\n${steamText}\n` : '';

    if (mode === 'upgrade') {
        const entries = Object.entries(parts && typeof parts === 'object' ? parts : {})
            .filter(([k, v]) => Object.hasOwn(CATEGORY_MAP, k) && v)
            .slice(0, 8);
        if (!entries.length) return res.status(400).json({ error: 'No saved parts' });

        const partLines = entries.map(([key, name]) => {
            const rec = lookupPart(key, clip(name, 200));
            return rec
                ? `[${rec.category}] ${rec.fullName}\n${rec.specs}`
                : `[${CATEGORY_MAP[key]}] ${clip(name, 200)}\n(No specs found in the database for this part.)`;
        });

        const contents =
            `Current build (specs from the local hardware database):

${partLines.join('\n\n')}

Primary use: ${clip(purpose, 100)}
What they want to run: ${clip(details)}
Budget for upgrades: ${clip(budget, 100) || 'not specified'}
${steamBlock}
Give an upgrade path for this build.`;

        const system = "You are a PC upgrade advisor inside a website. You are given the user's current parts with real specs from a hardware database, the software or games they want to run, and optionally a budget. " +
            "Work out which part limits them most for that software, then give an ordered upgrade path: what to upgrade first and why, what specs to aim for, and compatibility warnings (for example a new CPU may need a different socket, motherboard or RAM type). " +
            "Use only the provided specs for facts about their current parts. Software or game requirements that are not provided come from general knowledge, so say they should be double-checked. " +
            "The database has no prices, so never invent prices; if a budget is given, use it only to decide what order and how much to upgrade. If a part has no specs in the database, say so. Keep it concise. " + PLAIN_TEXT_RULE;

        return streamAnswer(res, contents, system);
    }

    // mode === 'simple': recommend a new build
    const contents =
        `Primary use: ${clip(purpose, 100)}
Specifics (games or software): ${clip(details)}
Budget: ${clip(budget, 100)}
${steamBlock}
Suggest a complete new PC build.`;

    const system = "You are a PC build advisor inside a website. Suggest a balanced new build for the person's use and budget. " +
        "Write exactly five lines, one per part, in this order and with these exact labels, each in the form 'Label: Part name - one short reason': CPU, Motherboard, GPU, Memory, Storage. " +
        "Put only the real product name first (brand, series and model, like a retailer listing) and keep the reason after ' - ' short. " +
        "Check that the CPU socket and motherboard match and that the memory type fits. " +
        "After the five lines, add one short note on what to upgrade first if they later have more money, and one short reminder to confirm availability and compatibility, because part names come from general knowledge and are not checked against a database. " +
        "The database has no prices, so do not quote prices; use the budget only to decide what tier of parts to pick. Keep it concise. " + PLAIN_TEXT_RULE;

    return streamAnswer(res, contents, system);
});

app.listen(PORT, () => {
    console.log(`Server is running cleanly! Access your website backend at http://localhost:${PORT}`);
});