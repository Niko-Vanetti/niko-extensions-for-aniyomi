const mangayomiSources = [{
    "name": "HeavenManga",
    "lang": "es",
    "baseUrl": "https://heavenmanga.com",
    "apiUrl": "",
    "iconUrl": "https://heavenmanga.com/favicon.ico",
    "typeSource": "single",
    "itemType": 0,
    "version": "0.1.5",
    "dateFormat": "",
    "dateFormatLocale": "",
    "pkgPath": "manga/src/es/heavenmanga.js"
}];

class DefaultExtension extends MProvider {
    constructor() { super(); this.client = new Client(); }
    getHeaders(url) {
        return {
            "Referer": this.source.baseUrl + "/",
            "User-Agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Safari/537.36"
        };
    }
    async getPopular(page) {
        const res = await this.client.get(`${this.source.baseUrl}/top?orderby=views&pages=${page}`, this.getHeaders());
        const doc = new Document(res.body);
        const list = [];
        for (const el of doc.select("div.page-item-detail")) {
            const a = el.selectFirst("a");
            if (!a) continue;
            let link = a.getHref || "";
            if (link.startsWith(this.source.baseUrl)) link = link.substring(this.source.baseUrl.length);
            const name = (el.selectFirst("div.manga-name")?.text || "").trim();
            const imageUrl = el.selectFirst("img")?.getSrc || "";
            if (name && link) list.push({ name, imageUrl, link });
        }
        return { list, hasNextPage: doc.selectFirst("ul.pagination a[rel='next']") != null };
    }
    async getLatestUpdates(page) {
        const url = page === 1 ? this.source.baseUrl : `${this.source.baseUrl}?pages=${page}`;
        const res = await this.client.get(url, this.getHeaders());
        const doc = new Document(res.body);
        const list = [];
        for (const el of doc.select("div.list-group-item")) {
            const a = el.selectFirst("a");
            if (!a) continue;
            let link = a.getHref || "";
            if (link.startsWith(this.source.baseUrl)) link = link.substring(this.source.baseUrl.length);
            const name = (a.selectFirst(".captitle")?.text || a.text || "").trim();
            const imageUrl = el.selectFirst("img")?.getSrc || "";
            if (name && link) list.push({ name, imageUrl, link });
        }
        return { list, hasNextPage: doc.selectFirst("ul.pagination a[rel='next']") != null };
    }
    async search(query, page, filters) {
        const q = encodeURIComponent(query.trim());
        const res = await this.client.get(`${this.source.baseUrl}/buscar?query=${q}&pages=${page}`, this.getHeaders());
        const doc = new Document(res.body);
        const list = [];
        for (const el of doc.select("div.c-tabs-item__content")) {
            const a = el.selectFirst("h4 a");
            if (!a) continue;
            let link = a.getHref || "";
            if (link.startsWith(this.source.baseUrl)) link = link.substring(this.source.baseUrl.length);
            const name = (a.text || "").trim();
            const img = el.selectFirst("img");
            const imageUrl = img ? (img.attr("data-src") || img.getSrc || "") : "";
            if (name && link) list.push({ name, imageUrl, link });
        }
        return { list, hasNextPage: doc.selectFirst("ul.pagination a[rel='next']") != null };
    }
    async getDetail(url) {
        const fullUrl = url.startsWith("http") ? url : this.source.baseUrl + url;
        const cleanUrl = fullUrl.startsWith(this.source.baseUrl) ? fullUrl.substring(this.source.baseUrl.length).replace(/\/+$/, "") : url;
        const res = await this.client.get(fullUrl, this.getHeaders(fullUrl));
        const doc = new Document(res.body);
        const detail = {
            name: (doc.selectFirst("h1")?.text || "").trim(),
            description: (doc.selectFirst("div.description-summary p")?.text || "").trim(),
            genre: doc.select("div.genres-content a").map(e => e.text.trim()).filter(Boolean),
            imageUrl: doc.selectFirst("div.summary_image img")?.attr("data-src") || doc.selectFirst("div.summary_image img")?.getSrc || "",
            status: 5,
            chapters: []
        };
        const apiUrl = `${this.source.baseUrl}${cleanUrl}?columns[0][data]=number&columns[0][orderable]=true&columns[1][data]=created_at&columns[1][searchable]=true&order[0][column]=1&order[0][dir]=desc&start=0&length=5000`;
        try {
            const cRes = await this.client.get(apiUrl, { ...this.getHeaders(fullUrl), "X-Requested-With": "XMLHttpRequest" });
            const json = JSON.parse(cRes.body);
            for (const c of (json.data || [])) {
                detail.chapters.push({ name: `Capítulo ${c.slug || c.id}`, url: `${cleanUrl}/${c.slug}#${c.id}` });
            }
        } catch (_) {}
        return detail;
    }
    async getPageList(url) {
        const id = url.split("#").pop();
        const res = await this.client.get(`${this.source.baseUrl}/manga/ver/${id}`, this.getHeaders());
        const m = /pUrl\s*=\s*(\[[\s\S]*?\])\s*;/.exec(res.body);
        if (!m) return [];
        try {
            const arr = JSON.parse(m[1]);
            return arr.map(p => (typeof p === "string" ? p : (p.imgURL || p.url || ""))).filter(Boolean);
        } catch (_) { return []; }
    }
    getFilterList() { return []; }
    getSourcePreferences() { return []; }
}
