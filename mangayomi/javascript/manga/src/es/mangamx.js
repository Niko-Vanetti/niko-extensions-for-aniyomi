const mangayomiSources = [{
    "name": "MangaOni",
    "lang": "es",
    "baseUrl": "https://manga-oni.com",
    "apiUrl": "",
    "iconUrl": "https://manga-oni.com/favicon.ico",
    "typeSource": "single",
    "itemType": 0,
    "version": "0.1.5",
    "dateFormat": "",
    "dateFormatLocale": "",
    "pkgPath": "manga/src/es/mangamx.js"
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
        const res = await this.client.get(`${this.source.baseUrl}/directorio?genero=false&estado=false&filtro=visitas&tipo=false&adulto=0&orden=desc&p=${page}`, this.getHeaders());
        const doc = new Document(res.body);
        const list = [];
        for (const a of doc.select("#article-div a")) {
            let link = a.getHref || "";
            if (link.startsWith(this.source.baseUrl)) link = link.substring(this.source.baseUrl.length);
            const img = a.selectFirst("img");
            const imageUrl = img ? (img.attr("data-src") || img.getSrc || "") : "";
            const name = (a.selectFirst("div:nth-child(2)")?.text || a.text || "").trim();
            if (name && link) list.push({ name, imageUrl, link });
        }
        return { list, hasNextPage: doc.selectFirst("ul.pagination a[rel='next']") != null };
    }
    async getLatestUpdates(page) {
        const res = await this.client.get(`${this.source.baseUrl}/recientes?p=${page}`, this.getHeaders());
        const doc = new Document(res.body);
        const list = [];
        for (const el of doc.select("div._1bJU3")) {
            const a = el.selectFirst("a[data-test='latest-update-name']") || el.selectFirst("a");
            if (!a) continue;
            let link = a.getHref || "";
            if (link.startsWith(this.source.baseUrl)) link = link.substring(this.source.baseUrl.length);
            const img = el.selectFirst("img");
            const imageUrl = img ? (img.attr("data-src") || img.getSrc || "") : "";
            const name = ((el.select("a").find(x => x.text.trim().length > 0)?.text) || (img ? img.attr("alt") : "") || a.text || "").trim();
            if (name && link) list.push({ name, imageUrl, link });
        }
        return { list, hasNextPage: doc.selectFirst("ul.pagination a[rel='next']") != null };
    }
    async search(query, page, filters) {
        const q = encodeURIComponent(query.trim());
        if (!q) return await this.getPopular(page);
        const res = await this.client.get(`${this.source.baseUrl}/buscar?q=${q}&p=${page}`, this.getHeaders());
        const doc = new Document(res.body);
        const list = [];
        for (const el of doc.select("#article-div > div")) {
            const a = el.selectFirst("a");
            if (!a) continue;
            let link = a.getHref || "";
            if (link.startsWith(this.source.baseUrl)) link = link.substring(this.source.baseUrl.length);
            const img = el.selectFirst("img");
            const imageUrl = img ? (img.getSrc || img.attr("data-src") || "") : "";
            const name = ((el.select("a").find(x => x.text.trim().length > 0)?.text) || (img ? img.attr("alt") : "") || a.text || "").trim();
            if (name && link) list.push({ name, imageUrl, link });
        }
        return { list, hasNextPage: doc.selectFirst("ul.pagination a[rel='next']") != null };
    }
    async getDetail(url) {
        const fullUrl = url.startsWith("http") ? url : this.source.baseUrl + url;
        const res = await this.client.get(fullUrl, this.getHeaders(fullUrl));
        const doc = new Document(res.body);
        const detail = {
            name: (doc.selectFirst("h1")?.text || "").trim(),
            imageUrl: doc.selectFirst("img[src*='cover']")?.getSrc || "",
            description: (doc.selectFirst("div#sinopsis")?.text || "").trim(),
            genre: doc.select("div#categ a").map(e => e.text.trim()).filter(Boolean),
            status: 5,
            chapters: []
        };
        for (const a of doc.select("div#c_list a")) {
            let h = a.getHref || "";
            if (h.startsWith(this.source.baseUrl)) h = h.substring(this.source.baseUrl.length);
            const num = a.selectFirst("span")?.attr("data-num") || "";
            detail.chapters.push({ name: num ? `Capítulo ${num}` : (a.text || "Capítulo").trim(), url: h });
        }
        return detail;
    }
    async getPageList(url) {
        const fullUrl = url.startsWith("http") ? url : this.source.baseUrl + url;
        const res = await this.client.get(fullUrl, this.getHeaders(fullUrl));
        const doc = new Document(res.body);
        const imgs = doc.select("#vungdoc img, img.img-fluid, .reader-area img").map(i => i.attr("data-src") || i.getSrc || "").filter(s => s && s.startsWith("http"));
        return imgs;
    }
    getFilterList() { return []; }
    getSourcePreferences() { return []; }
}
