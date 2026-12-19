const mangayomiSources = [{
    "name": "InManga",
    "lang": "es",
    "baseUrl": "https://inmanga.com",
    "apiUrl": "",
    "iconUrl": "https://inmanga.com/favicon.ico",
    "typeSource": "single",
    "itemType": 0,
    "version": "0.1.0",
    "dateFormat": "",
    "dateFormatLocale": "",
    "pkgPath": "manga/src/es/inmanga.js"
}];

class DefaultExtension extends MProvider {
    constructor() { super(); this.client = new Client(); this.cdn = "https://cdn1.intomanga.com"; }
    getHeaders(url) {
        return {
            "Referer": this.source.baseUrl + "/",
            "User-Agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Safari/537.36",
            "Content-Type": "application/x-www-form-urlencoded; charset=UTF-8"
        };
    }
    async consult(skip, name, sortBy) {
        const take = 20;
        const body = `filter[generes][]= -1&filter[queryString]=${encodeURIComponent(name || "")}&filter[skip]=${skip}&filter[take]=${take}&filter[sortby]=${sortBy}`;
        const res = await this.client.post(`${this.source.baseUrl}/manga/getMangasConsultResult`, this.getHeaders(), body);
        const doc = new Document(res.body);
        const list = [];
        for (const a of doc.select("body > a")) {
            let link = a.getHref || "";
            if (link.startsWith(this.source.baseUrl)) link = link.substring(this.source.baseUrl.length);
            const title = (a.selectFirst("h4.m0")?.text || "").trim();
            const img = a.selectFirst("img");
            let imageUrl = img ? (img.attr("data-src") || img.getSrc || "") : "";
            if (imageUrl && imageUrl.startsWith("/")) imageUrl = this.source.baseUrl + imageUrl;
            if (title && link) list.push({ name: title, imageUrl, link });
        }
        return { list, hasNextPage: list.length >= take };
    }
    async getPopular(page) { return await this.consult((page - 1) * 20, "", 1); }
    async getLatestUpdates(page) { return await this.consult((page - 1) * 20, "", 3); }
    async search(query, page, filters) { return await this.consult((page - 1) * 20, query.trim(), 1); }
    async getDetail(url) {
        const fullUrl = url.startsWith("http") ? url : this.source.baseUrl + url;
        const mangaId = fullUrl.split("/").pop();
        const res = await this.client.get(fullUrl, this.getHeaders(fullUrl));
        const doc = new Document(res.body);
        const detail = {
            name: (doc.selectFirst("div.col-md-9 h1")?.text || "").trim(),
            description: (doc.selectFirst("div.col-md-9 div.panel-body")?.text || "").trim(),
            imageUrl: doc.selectFirst("div.col-md-3 div.panel.widget img")?.getSrc || "",
            genre: [],
            status: 5,
            chapters: []
        };
        const cRes = await this.client.get(`${this.source.baseUrl}/chapter/getall?mangaIdentification=${mangaId}`, {
            "Referer": fullUrl,
            "X-Requested-With": "XMLHttpRequest"
        });
        try {
            const outer = JSON.parse(cRes.body);
            const inner = JSON.parse(outer.data || "{}");
            const arr = inner.result || [];
            arr.sort((a, b) => (b.Number || 0) - (a.Number || 0));
            for (const c of arr) {
                detail.chapters.push({
                    name: `Capítulo ${c.FriendlyChapterNumber || c.Number}`,
                    url: `/chapter/chapterIndexControls?identification=${c.Identification}`
                });
            }
        } catch (_) {}
        return detail;
    }
    async getPageList(url) {
        const fullUrl = url.startsWith("http") ? url : this.source.baseUrl + url;
        const res = await this.client.get(fullUrl, this.getHeaders(fullUrl));
        const doc = new Document(res.body);
        const chapterId = doc.selectFirst("input#ChapterIdentification")?.attr("value") || "";
        const mangaId = doc.selectFirst("input#MangaIdentification")?.attr("value") || "";
        return doc.select("img.ImageContainer").map(img => `${this.cdn}/i/m/${mangaId}/c/${chapterId}/o/${img.attr("id")}.jpg`);
    }
    getFilterList() { return []; }
    getSourcePreferences() { return []; }
}
