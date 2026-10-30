require('dotenv').config();
const { GoogleGenAI } = require('@google/genai');

const ai = new GoogleGenAI({ apiKey: process.env.GEMINI_API_KEY });

(async () => {
    const names = [];
    try {
        const pager = await ai.models.list();
        for await (const m of pager) {
            const n = (m.name || '').replace('models/', '');
            if (/gemini/i.test(n) && !/(embed|image|tts|live|audio|robotics|vision|imagen|veo)/i.test(n)) names.push(n);
        }
    } catch (e) {
        console.log('Could not list models:', e.status || e.name, e.message?.slice(0, 200));
        return;
    }
    console.log('Text models found:', names.length, '\n');

    for (const name of names.slice(0, 12)) {
        const t0 = Date.now();
        try {
            const r = await ai.models.generateContent({
                model: name,
                contents: 'Say hi',
                config: { httpOptions: { timeout: 15000 } }
            });
            console.log(`OK     ${String(Date.now() - t0).padStart(6)} ms  ${name}  ->  ${r.text?.slice(0, 30).replace(/\n/g, ' ')}`);
        } catch (e) {
            console.log(`FAILED ${String(Date.now() - t0).padStart(6)} ms  ${name}  ->  ${e.status || e.name} ${e.message?.slice(0, 80)}`);
        }
    }
})();