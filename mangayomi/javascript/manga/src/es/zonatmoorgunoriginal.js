const mangayomiSources = [{
    "name": "ZonaTMO.org (unoriginal)",
    "lang": "es",
    "baseUrl": "https://zonatmo.org",
    "apiUrl": "",
    "iconUrl": "https://zonatmo.org/favicon.ico",
    "typeSource": "single",
    "itemType": 0,
    "version": "0.1.1",
    "dateFormat": "",
    "dateFormatLocale": "",
    "pkgPath": "manga/src/es/zonatmoorgunoriginal.js"
}];

class DefaultExtension extends MProvider {
    constructor() { super(); this.client = new Client(); }
    getHeaders(url) {
        return {
            "Referer": this.source.baseUrl + "/biblioteca",
            "User-Agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Safari/537.36"
        };
    }
    async parseGrid(url) {
        const res = await this.client.get(url, this.getHeaders(url));
        const doc = new Document(res.body);
        const list = [];
        for (const el of doc.select("#library-grid .element")) {
            const a = el.selectFirst("a[href*='/library/']");
            if (!a) continue;
            let link = a.getHref || "";
            if (link.startsWith(this.source.baseUrl)) link = link.substring(this.source.baseUrl.length);
            const name = (a.selectFirst(".thumbnail-title h4")?.attr("title") || a.selectFirst("h4")?.text || "").trim();
            const imageUrl = a.selectFirst("img.cover-bg-img")?.getSrc || a.selectFirst("img")?.getSrc || "";
            if (name && link) list.push({ name, imageUrl, link });
        }
        return { list, hasNextPage: doc.selectFirst("a[rel='next']") != null };
    }
    async getPopular(page) { return await this.parseGrid(`${this.source.baseUrl}/biblioteca?order_item=likes_count&order_dir=desc&_pg=1&page=${page}`); }
    async getLatestUpdates(page) {
        const res = await this.client.get(`${this.source.baseUrl}/ultimas-subidas?page=${page}`, this.getHeaders());
        const doc = new Document(res.body);
        const list = [];
        for (const el of doc.select(".upload-file-row")) {
            const a = el.selectFirst("a[href*='/library/']") || el.selectFirst("a");
            if (!a) continue;
            let link = a.getHref || "";
            if (link.startsWith(this.source.baseUrl)) link = link.substring(this.source.baseUrl.length);
            const name = (el.selectFirst(".upc__title")?.text || "").trim();
            const imageUrl = el.selectFirst("img.upc__img")?.getSrc || "";
            if (name && link) list.push({ name, imageUrl, link });
        }
        return { list, hasNextPage: doc.selectFirst("a[rel='next']") != null };
    }
    async search(query, page, filters) {
        const q = encodeURIComponent(query.trim());
        const url = q ? `${this.source.baseUrl}/biblioteca?title=${q}&_pg=1&page=${page}` : `${this.source.baseUrl}/biblioteca?page=${page}`;
        return await this.parseGrid(url);
    }
    async getDetail(url) {
        const fullUrl = url.startsWith("http") ? url : this.source.baseUrl + url;
        const res = await this.client.get(fullUrl, this.getHeaders(fullUrl));
        const doc = new Document(res.body);
        const detail = {
            name: (doc.selectFirst("h1.zt-hd__title")?.text || "").trim(),
            imageUrl: doc.selectFirst(".zt-hd__cover img")?.getSrc || "",
            description: (doc.selectFirst("#manga-synopsis")?.text || "").trim(),
            genre: doc.select("a.zt-hd__genre").map(e => e.text.trim()).filter(Boolean),
            status: doc.selectFirst(".zt-hd__state--publishing") ? 0 : doc.selectFirst(".zt-hd__state--ended") ? 1 : 5,
            chapters: []
        };
        for (const row of doc.select("li.upload-link")) {
            const num = row.attr("data-chapter-number") || "";
            for (const link of row.select(".chapter-detail a[href*='/view_uploads/']")) {
                let h = link.getHref || "";
                if (h.startsWith(this.source.baseUrl)) h = h.substring(this.source.baseUrl.length);
                const scan = (link.parent()?.selectFirst("a[href*='/groups/']")?.text || "").trim();
                detail.chapters.push({ name: num ? `Capítulo ${num}` : "Capítulo", url: h, scanlator: scan });
            }
        }
        return detail;
    }
    async getPageList(url) {
        const fullUrl = url.startsWith("http") ? url : this.source.baseUrl + url;
        const res = await this.client.get(fullUrl, this.getHeaders(fullUrl));
        const doc = new Document(res.body);
        return doc.select("#reader-wrap img.reader-image").map(i => i.getSrc || i.attr("data-src") || "").filter(Boolean);
    }
    getFilterList() { return []; }
    getSourcePreferences() { return []; }
}
