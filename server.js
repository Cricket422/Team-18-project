require('dotenv').config();
const express = require('express');
const fs = require('fs');
const path = require('path');
const { GoogleGenAI } = require('@google/genai');

const app = express();
const PORT = 8080;

const ai = new GoogleGenAI({ apiKey: process.env.GEMINI_API_KEY });

app.use(express.json());
app.use(express.static('public'));

const knowledgeBasePath = path.join(__dirname, 'ai_knowledge_base.txt');

// ---------- Load and parse the database into records ----------
const records = [];
try {
    if (!fs.existsSync(knowledgeBasePath)) {
        console.error("ERROR: 'ai_knowledge_base.txt' not found! Run compileData.js first.");
        process.exit(1);
    }
    let category = "";
    let name = "";
    for (const line of fs.readFileSync(knowledgeBasePath, 'utf8').split('\n')) {
        if (line.startsWith('=== CATEGORY:')) {
            category = line.replace('=== CATEGORY:', '').replace('===', '').trim();
        } else if (line.startsWith('- Product:')) {
            name = line.replace('- Product:', '').trim();
        } else if (line.startsWith('  Specs: ')) {
            try {
                const d = JSON.parse(line.slice(9));
                delete d.identifiers;
                delete d.opendb_id;
                if (d.general_product_information) delete d.general_product_information.manufacturer_url;
                const fullName = (d.metadata && d.metadata.name) || name;
                const specs = JSON.stringify(d);
                records.push({
                    category,
                    fullName,
                    specs,
                    haystack: `${category} ${fullName} ${specs}`.toLowerCase(),
                    nameLower: `${category} ${fullName}`.toLowerCase()
                });
            } catch (e) { /* skip malformed line */ }
        }
    }
    console.log(`Loaded ${records.length} products into memory.`);
} catch (err) {
    console.error("Failed to read context file:", err);
    process.exit(1);
}

// ---------- Retrieval: pick the most relevant records for a question ----------
const STOPWORDS = new Set(['the', 'a', 'an', 'is', 'are', 'of', 'for', 'and', 'or', 'to', 'in', 'on', 'with', 'what', 'which', 'how', 'much', 'many', 'does', 'do', 'can', 'i', 'my', 'me', 'best', 'good', 'vs', 'than', 'this', 'that', 'it', 'be', 'have', 'has', 'about', 'tell', 'show', 'compare', 'between']);

function findRelevant(query, limit = 15) {
    const words = query.toLowerCase().match(/[a-z0-9][a-z0-9.\-]*/g) || [];
    const terms = words.filter(w => !STOPWORDS.has(w) && w.length > 1);
    if (!terms.length) return [];

    const scored = [];
    for (const r of records) {
        let score = 0;
        for (const t of terms) {
            if (r.nameLower.includes(t)) score += 3;
            else if (r.haystack.includes(t)) score += 1;
        }
        if (score > 0) scored.push({ r, score });
    }
    scored.sort((a, b) => b.score - a.score);
    return scored.slice(0, limit).map(s => s.r);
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
async function steamLookup(query) {
    // Added 'and' to the regex strip list so Steam searches for "Elden Ring" instead of "and Elden Ring"
    const term = query
        .replace(/\b(can|could|will|would|my|pc|computer|laptop|run|play|game|steam|requirements?|system|specs?|minimum|recommended|for|does|do|i|the|a|an|is|what|are|of|on|at|to|how|well|ryzen|rtx|gtx|intel|core|radeon|nvidia|amd|and|\d+)\b/gi, ' ')
        .replace(/[?!.,]/g, ' ')
        .replace(/\s+/g, ' ')
        .trim();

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

// ---------- API route ----------
app.post('/api/ask-hardware', async (req, res) => {
    const { query } = req.body;
    if (!query) return res.status(400).json({ error: "Query is required" });

    const matches = findRelevant(query);
    const wantsSteam = /\b(steam|game|games|run|play|fps|requirements?)\b/i.test(query);
    const steamInfo = wantsSteam ? await steamLookup(query) : null;

    if (!matches.length && !steamInfo) {
        return res.json({ answer: "I couldn't find any matching products in the database. Try including a part name or model number." });
    }

    const context = [
        ...matches.map(r => `[${r.category}] ${r.fullName}\n${r.specs}`),
        ...(steamInfo ? [steamInfo] : [])
    ].join('\n\n');

    const contents = `Here are the most relevant entries from the local hardware dataset and Steam:\n\n${context}\n\nQuestion: ${query}`;
    const config = {
        systemInstruction: "You are an expert PC hardware assistant inside a website. You answer using the provided BuildCores OpenDB dataset entries and Steam system requirements. Only use facts present in the entries; if they don't contain the answer, say so.",
        temperature: 0.1
    };

    for (let attempt = 1; attempt <= 4; attempt++) {
        try {
            const response = await ai.models.generateContent({
                model: 'gemini-3.8-flash', // Corrected valid model name
                contents,
                config
            });
            return res.json({ answer: response.text });
        } catch (error) {
            const retryable = error.status === 503 || error.status === 429;
            console.error(`Gemini API Error (attempt ${attempt}):`, error.status || error.name, error.message?.slice(0, 120));
            if (!retryable || attempt === 4) {
                return res.status(500).json({ error: "The AI agent is busy right now. Please try again in a moment." });
            }
            await new Promise(r => setTimeout(r, attempt * 2000));
        }
    }
});

app.listen(PORT, () => {
    console.log(`Server is running cleanly! Access your website backend at http://localhost:${PORT}`);
});