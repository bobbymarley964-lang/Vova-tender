package ru.vova.tender

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.text.Html
import android.util.Xml
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.xmlpull.v1.XmlPullParser
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

private data class TenderItem(
    val id: String,
    val title: String,
    val subject: String,
    val customer: String,
    val link: String,
    val description: String,
    val published: String,
    val deadline: String,
    val law: String,
    val direction: String,
    val price: String = "",
    val platform: String = "",
    val region: String = "",
    val address: String = "",
    val procurementNumber: String = "",
    val stage: String = ""
)

private val eisRegions = listOf(
    "Вся Россия",
    "Республика Адыгея", "Республика Алтай", "Республика Башкортостан", "Республика Бурятия",
    "Республика Дагестан", "Донецкая Народная Республика", "Республика Ингушетия",
    "Кабардино-Балкарская Республика", "Республика Калмыкия", "Карачаево-Черкесская Республика",
    "Республика Карелия", "Республика Коми", "Республика Крым", "Луганская Народная Республика",
    "Республика Марий Эл", "Республика Мордовия", "Республика Саха (Якутия)", "Республика Северная Осетия — Алания",
    "Республика Татарстан", "Республика Тыва", "Удмуртская Республика", "Республика Хакасия",
    "Чеченская Республика", "Чувашская Республика",
    "Алтайский край", "Забайкальский край", "Камчатский край", "Краснодарский край", "Красноярский край",
    "Пермский край", "Приморский край", "Ставропольский край", "Хабаровский край",
    "Амурская область", "Архангельская область", "Астраханская область", "Белгородская область",
    "Брянская область", "Владимирская область", "Волгоградская область", "Вологодская область",
    "Воронежская область", "Запорожская область", "Ивановская область", "Иркутская область",
    "Калининградская область", "Калужская область", "Кемеровская область — Кузбасс", "Кировская область",
    "Костромская область", "Курганская область", "Курская область", "Ленинградская область",
    "Липецкая область", "Магаданская область", "Московская область", "Мурманская область",
    "Нижегородская область", "Новгородская область", "Новосибирская область", "Омская область",
    "Оренбургская область", "Орловская область", "Пензенская область", "Псковская область",
    "Ростовская область", "Рязанская область", "Самарская область", "Саратовская область",
    "Сахалинская область", "Свердловская область", "Смоленская область", "Тамбовская область",
    "Тверская область", "Томская область", "Тульская область", "Тюменская область",
    "Ульяновская область", "Челябинская область", "Ярославская область",
    "Москва", "Санкт-Петербург", "Севастополь",
    "Еврейская автономная область", "Ненецкий автономный округ", "Ханты-Мансийский автономный округ — Югра",
    "Чукотский автономный округ", "Ямало-Ненецкий автономный округ",
    "Байконур"
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { VovaTenderScreen { url -> startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } }
    }
}

private fun eisUrl(keyword: String, law: String, page: Int, regionId: String, stages: Set<String>): String {
    val params = mutableListOf(
        "searchString=" + URLEncoder.encode(keyword, "UTF-8"),
        "morphology=on", "pageNumber=$page", "sortDirection=false",
        "recordsPerPage=_50", "showLotsInfoHidden=false", "sortBy=UPDATE_DATE",
        if (law == "44-ФЗ") "fz44=on" else "fz223=on", "currencyIdGeneral=-1"
    )
    // EIS extended search expects a checkbox parameter, not regions=<id>.
    if (regionId.isNotBlank()) {
        params += "region_regions_$regionId=region_regions_$regionId"
        params += "regions=$regionId"
        params += "regionDeleted=false"
    }
    // Do not combine all mutually exclusive stage filters when all stages are requested.
    if (stages.size < 4) {
        if ("Подача заявок" in stages) params += "af=on"
        if ("Работа комиссии" in stages) params += "ca=on"
        if ("Закупка завершена" in stages) params += "pc=on"
        if ("Закупка отменена" in stages) params += "pa=on"
    }
    return "https://zakupki.gov.ru/epz/order/extendedsearch/results.html?" + params.joinToString("&")
}

private fun eisRssUrl(keyword: String, law: String): String {
    val lawParam = if (law == "44-ФЗ") "fz44=on" else "fz223=on"
    return "https://zakupki.gov.ru/epz/order/extendedsearch/rss.html?searchString=" +
        URLEncoder.encode(keyword, "UTF-8") + "&morphology=on&pageNumber=1&" + lawParam
}

private fun fetchEisHtml(url: String): Document = Jsoup.connect(url)
    .userAgent("Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 Chrome/130 Mobile Safari/537.36")
    .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8").timeout(25000).get()
private fun resolveRegionId(region: String): String {
    if (region.isBlank() || region == "Вся Россия") return ""
    // Never guess an internal EIS region ID: resolve it from the live public search form.
    return try {
        val form = fetchEisHtml("https://zakupki.gov.ru/epz/order/extendedsearch/search.html")
        val normalized = region.trim().replace(Regex("\\s+"), " ")
        val input = form.select("input[name^=region_regions_]").firstOrNull { element ->
            val id = element.id()
            val label = (if (id.isNotBlank()) form.selectFirst("label[for=$id]")?.text().orEmpty() else "") +
                " " + element.parent()?.text().orEmpty() + " " + element.parent()?.parent()?.text().orEmpty()
            label.trim().replace(Regex("\\s+"), " ").equals(normalized, true)
        }
        Regex("region_regions_(\\d+)").find(input?.attr("name").orEmpty())?.groupValues?.getOrNull(1)
            .orEmpty()
    } catch (_: Exception) {
        ""
    }
}

private fun parseSearchResults(doc: Document, law: String, direction: String): List<TenderItem> =
    doc.select("div.search-registry-entry-block, div.registry-entry__form").mapNotNull { card ->
        val numberLink = card.selectFirst(".registry-entry__header-mid__number a, a[href*=regNumber]")
        val link = numberLink?.absUrl("href").orEmpty().ifBlank { numberLink?.attr("href").orEmpty() }
        val number = Regex("(?:regNumber=|/)(\\d{10,})").find(link)?.groupValues?.getOrNull(1).orEmpty()
            .ifBlank { numberLink?.text()?.replace(Regex("\\D"), "").orEmpty() }
        val title = card.selectFirst(".registry-entry__header-mid__title")?.text()?.trim().orEmpty()
        val subject = card.select(".registry-entry__body-value").map { it.text().trim() }.firstOrNull { it.isNotBlank() }.orEmpty().ifBlank { title }
        val customerLink = card.selectFirst("a[href*=organizationId], a[href*=agencyId], .registry-entry__body-href a")
        val customer = customerLink?.text()?.trim().orEmpty()
            .ifBlank { extractField(card.text(), listOf("Наименование заказчика", "Заказчик")) }
        val price = card.selectFirst(".price-block__value")?.text()?.trim().orEmpty()
        var published = ""; var deadline = ""
        card.select(".data-block").forEach { block ->
            val label = block.selectFirst(".data-block__title")?.text()?.trim().orEmpty()
            val value = block.selectFirst(".data-block__value")?.text()?.trim().orEmpty()
            when {
                label.contains("Размещ", true) || label.contains("Опублик", true) -> published = value
                label.contains("Окончание", true) && label.contains("заяв", true) -> deadline = value
                label.contains("срок подачи", true) -> deadline = value
            }
        }
        if (published.isBlank()) published = extractField(card.text(), listOf("Дата размещения", "Дата публикации"))
        if (deadline.isBlank()) deadline = extractDeadline(card.text())
        val stage = detectStage(card.text())
        if (link.isBlank() && number.isBlank() && title.isBlank() && subject.isBlank()) return@mapNotNull null
        TenderItem(number.ifBlank { link.ifBlank { title } }, title.ifBlank { subject }, subject, customer, link, card.text(), published, deadline, law, direction, price = price, procurementNumber = number, stage = stage)
    }

private fun cleanHtml(value: String): String =
    Html.fromHtml(value, Html.FROM_HTML_MODE_LEGACY).toString()
        .replace('\u00a0', ' ')
        .replace(Regex("[ \\t]+"), " ")
        .replace(Regex(" *\\n *"), "\n")
        .trim()

private fun extractField(text: String, labels: List<String>): String {
    val lines = text.lines().map { it.trim() }.filter { it.isNotBlank() }
    val nextField = Regex("^(?:Начальная цена(?:\\s+(?:контракта|договора))?|Цена контракта|Валюта|Размещено|Дата публикации|Окончание|Срок подачи|Подача заявок|Номер извещения|Способ закупки|Электронная площадка|Место поставки|Наименование объекта закупки|Объект закупки)\\s*[:：]", RegexOption.IGNORE_CASE)
    for (i in lines.indices) {
        val line = lines[i]
        val label = labels.firstOrNull { line.contains(it, ignoreCase = true) } ?: continue
        val after = line.substringAfter(label, "").trim().trim(':', '-', ' ')
        if (after.isNotBlank() && after.length > 2 && !nextField.containsMatchIn(after)) return after
        for (j in i + 1 until minOf(i + 4, lines.size)) {
            val candidate = lines[j].trim()
            if (candidate.isNotBlank() && !nextField.containsMatchIn(candidate) &&
                labels.none { candidate.contains(it, true) }) return candidate
        }
    }
    return ""
}
private fun readFeed(url: String, law: String, direction: String): List<TenderItem> {
    val connection = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 18000
        readTimeout = 25000
        requestMethod = "GET"
        setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 Chrome/130 Mobile Safari/537.36")
        setRequestProperty("Accept", "application/rss+xml, application/xml, text/xml, */*")
    }
    try {
        val code = connection.responseCode
        if (code !in 200..299) throw IllegalStateException("ЕИС ответила HTTP $code")
        val parser = Xml.newPullParser()
        parser.setInput(connection.inputStream, "UTF-8")
        val result = mutableListOf<TenderItem>()
        var event = parser.eventType
        var inItem = false
        var tag = ""
        var title = ""
        var link = ""
        var guid = ""
        var description = ""
        var published = ""
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    tag = parser.name.lowercase()
                    if (tag == "item" || tag == "entry") {
                        inItem = true
                        title = ""; link = ""; guid = ""; description = ""; published = ""
                    } else if (inItem && tag == "link") {
                        val href = parser.getAttributeValue(null, "href")
                        if (!href.isNullOrBlank()) link = href
                    }
                }
                XmlPullParser.TEXT, XmlPullParser.CDSECT -> if (inItem) {
                    val value = parser.text.orEmpty()
                    when (tag) {
                        "title" -> title += value
                        "link" -> if (link.isBlank()) link = value.trim()
                        "guid", "id" -> guid += value
                        "description", "summary", "content" -> description += value
                        "pubdate", "published", "updated" -> published += value
                    }
                }
                XmlPullParser.END_TAG -> {
                    val end = parser.name.lowercase()
                    if ((end == "item" || end == "entry") && inItem) {
                        val identity = guid.ifBlank { link }.ifBlank { title }
                        if (title.isNotBlank()) {
                            val plain = cleanHtml(description)
                            val customer = extractField(plain, listOf(
                                "Наименование заказчика", "Полное наименование заказчика", "Заказчик",
                                "Организация, осуществляющая закупку"
                            )).ifBlank {
                                Regex("(?:Заказчик|Наименование заказчика)\\s*[:：]\\s*([^\\n]{4,200})", RegexOption.IGNORE_CASE)
                                    .find(plain)?.groupValues?.getOrNull(1)?.trim().orEmpty()
                            }
                            val subject = extractField(plain, listOf("Наименование объекта закупки", "Предмет закупки", "Объект закупки"))
                            val deadline = extractDeadline(plain).ifBlank { extractField(plain, listOf(
                                "Дата и время окончания срока подачи заявок",
                                "Окончание срока подачи заявок",
                                "Дата окончания подачи заявок",
                                "Срок окончания подачи заявок"
                            )) }
                            result.add(TenderItem(
                                identity, title.trim(), subject.ifBlank { title.trim() }, customer,
                                link.trim(), plain, published.trim(), deadline, law, direction
                            ))
                        }
                        inItem = false
                    }
                    tag = ""
                }
            }
            event = parser.next()
        }
        return result
    } finally {
        connection.disconnect()
    }
}

private fun parseNoticeXml(xml: String, item: TenderItem): TenderItem {
    val parser = Xml.newPullParser()
    parser.setInput(xml.reader())
    var event = parser.eventType
    val path = mutableListOf<String>()
    var customer = ""
    var subject = ""
    var deadline = ""
    var published = ""
    var price = ""
    var platform = ""
    var place = ""
    var purchaseNumber = ""
    while (event != XmlPullParser.END_DOCUMENT) {
        when (event) {
            XmlPullParser.START_TAG -> path.add(parser.name.substringAfter(':').lowercase())
            XmlPullParser.TEXT, XmlPullParser.CDSECT -> {
                val value = parser.text.orEmpty().trim()
                val tag = path.lastOrNull().orEmpty()
                if (value.isNotBlank()) {
                    val parentPath = path.dropLast(1)
                    val customerContext = parentPath.any {
                        it.contains("customer") || it.contains("responsible") ||
                            it.contains("organizationinfo") || it == "purchaseparticipant"
                    }
                    when {
                        tag in setOf("fullname", "name", "organizationname", "orgname", "shortname", "shortorganizationname") &&
                            customerContext && customer.isBlank() &&
                            parentPath.none { it == "etp" || it == "kladr" } -> customer = value
                        tag in setOf("purchaseobjectinfo", "purchaseobjectname", "objectinfo") && subject.isBlank() -> subject = value
                        tag in setOf("enddate", "applicationenddate", "applicationenddatetime",
                            "enddatetime", "bidenddate", "bidenddatetime", "submissionenddate", "deadlinedate", "collectingenddate", "deadline") && deadline.isBlank() -> deadline = value
                        tag in setOf("publishdtineis", "docpublishdate", "publishdate") && published.isBlank() -> published = value
                        tag in setOf("maxprice", "maxpricevalue") && price.isBlank() -> price = value
                        tag == "purchasenumber" && purchaseNumber.isBlank() -> purchaseNumber = value
                        tag in setOf("deliveryplace", "deliveryplaceinfo", "placeofdelivery") && place.isBlank() -> place = value
                        tag in setOf("name", "fullname") && parentPath.any { it == "etp" } && platform.isBlank() -> platform = value
                    }
                }
            }
            XmlPullParser.END_TAG -> if (path.isNotEmpty()) path.removeAt(path.lastIndex)
        }
        event = parser.next()
    }
    val number = purchaseNumber.ifBlank {
        Regex("[?&]regNumber=([^&]+)", RegexOption.IGNORE_CASE).find(item.link)?.groupValues?.getOrNull(1).orEmpty()
    }
    return item.copy(
        customer = customer.ifBlank { item.customer },
        subject = subject.ifBlank { item.subject.ifBlank { item.title } },
        deadline = deadline.ifBlank { item.deadline },
        published = published.ifBlank { item.published },
        price = price.ifBlank { item.price },
        platform = platform.ifBlank { item.platform },
        address = place.ifBlank { item.address },
        region = item.region.ifBlank { extractRegion(place) },
        procurementNumber = number
    )
}

private fun extractRegion(text: String): String {
    val normalized = text.lowercase()
    return eisRegions.firstOrNull { it != "Вся Россия" && normalized.contains(it.lowercase()) }.orEmpty()
}

private fun parseLabeledHtml(doc: Document, item: TenderItem): TenderItem {
    fun fromRows(labels: List<String>): String {
        for (row in doc.select("tr")) {
            val cells = row.select("th,td")
            if (cells.size >= 2 && labels.any { cells.first()?.text()?.contains(it, true) == true }) {
                val value = cells.drop(1).joinToString(" ") { it.text().trim() }.trim()
                if (value.isNotBlank()) return value
            }
        }
        return ""
    }
    val text = doc.body().wholeText().replace('\u00a0', ' ')
    fun fromText(labels: List<String>): String {
        val lines = text.lines().map { it.trim() }.filter { it.isNotBlank() }
        val otherLabel = Regex("^(?:заказчик|наименование заказчика|объект закупки|предмет договора|начальная цена(?:\\s+(?:контракта|договора))?|дата размещения|дата публикации|окончание подачи заявок|дата и время окончания срока подачи заявок|место поставки|место оказания услуг)\\s*[:：]", RegexOption.IGNORE_CASE)
        for (i in lines.indices) {
            val line = lines[i]
            val label = labels.firstOrNull { line.equals(it, true) || line.startsWith(it, true) } ?: continue
            val inline = line.removePrefix(label).trim().trim(':', '—', '-')
            if (inline.isNotBlank() && inline.length > 2 && !otherLabel.containsMatchIn(inline)) return inline
            if (i + 1 < lines.size && lines[i + 1].length > 2 && !otherLabel.containsMatchIn(lines[i + 1])) return lines[i + 1]
        }
        return ""
    }
    val customer = fromRows(listOf("Заказчик", "Наименование заказчика", "Полное наименование заказчика"))
        .ifBlank { fromText(listOf("Заказчик", "Наименование заказчика", "Полное наименование заказчика")) }
    val subject = fromRows(listOf("Объект закупки", "Наименование объекта закупки", "Предмет договора"))
        .ifBlank { fromText(listOf("Объект закупки", "Наименование объекта закупки", "Предмет договора")) }
    val deadline = fromRows(listOf("Окончание подачи заявок", "Дата и время окончания срока подачи заявок", "Дата окончания подачи заявок"))
        .ifBlank { fromText(listOf("Окончание подачи заявок", "Дата и время окончания срока подачи заявок", "Дата окончания подачи заявок")) }
    val published = fromRows(listOf("Дата размещения", "Дата публикации"))
        .ifBlank { fromText(listOf("Дата размещения", "Дата публикации")) }
    val price = fromRows(listOf("Начальная цена", "Начальная (максимальная) цена договора", "НМЦД"))
        .ifBlank { fromText(listOf("Начальная цена", "Начальная (максимальная) цена договора", "НМЦД")) }
    val allText = doc.body().text()
    val region = extractRegion(allText)
    return item.copy(
        customer = customer.ifBlank { item.customer },
        subject = subject.ifBlank { item.subject.ifBlank { item.title } },
        deadline = deadline.ifBlank { item.deadline },
        published = published.ifBlank { item.published },
        price = price.ifBlank { item.price },
        region = region.ifBlank { item.region },
        address = fromRows(listOf("Место поставки", "Место оказания услуг", "Место выполнения работ"))
            .ifBlank { item.address }
    )
}

private fun fetchNoticeXml(item: TenderItem): TenderItem {
    return try {
        if (item.law == "223-ФЗ") {
            val doc = Jsoup.connect(item.link)
                .userAgent("Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 Chrome/130 Mobile Safari/537.36")
                .timeout(15000).get()
            val parsed = parseLabeledHtml(doc, item)
            val pageText = doc.body().text()
            val stage = detectStage(pageText)
            val deadline = parsed.deadline.ifBlank { extractDeadline(pageText) }
            parsed.copy(deadline = deadline, stage = stage)
        } else {
            val number = Regex("[?&]regNumber=([^&]+)", RegexOption.IGNORE_CASE)
                .find(item.link)?.groupValues?.getOrNull(1) ?: return item
            val url = "https://zakupki.gov.ru/epz/order/notice/printForm/viewXml.html?regNumber=$number"
            val connection = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 12000
                readTimeout = 18000
                requestMethod = "GET"
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 Chrome/130 Mobile Safari/537.36")
                setRequestProperty("Accept", "application/xml, text/xml, */*")
            }
            try {
                val parsed = if (connection.responseCode in 200..299) {
                    parseNoticeXml(connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }, item)
                } else item
                val doc = try {
                    Jsoup.connect(item.link).userAgent("Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 Chrome/130 Mobile Safari/537.36")
                        .timeout(10000).get()
                } catch (_: Exception) { null }
                val htmlParsed = if (doc != null) parseLabeledHtml(doc, parsed) else parsed
                val pageText = doc?.body()?.text().orEmpty()
                htmlParsed.copy(
                    deadline = htmlParsed.deadline.ifBlank { extractDeadline(pageText) },
                    stage = detectStage(pageText),
                    customer = htmlParsed.customer.ifBlank { parsed.customer }
                )
            } finally {
                connection.disconnect()
            }
        }
    } catch (_: Exception) {
        item
    }
}

private fun extractDeadline(text: String): String {
    val labels = listOf(
        "Дата и время окончания срока подачи заявок",
        "Окончание срока подачи заявок",
        "Окончание подачи заявок",
        "Дата окончания срока подачи заявок",
        "Дата окончания подачи заявок"
    )
    val labelPattern = labels.joinToString("|") { Regex.escape(it) }
    return Regex("(?:$labelPattern)\\s*[:：]?\\s*(\\d{2}\\.\\d{2}\\.\\d{4}(?:\\s+\\d{2}:\\d{2})?)", RegexOption.IGNORE_CASE)
        .find(text)?.groupValues?.getOrNull(1).orEmpty()
}

private fun detectStage(text: String): String = when {
    text.contains("Закупка отменена", true) || text.contains("Процедура отменена", true) -> "Закупка отменена"
    text.contains("Закупка завершена", true) || text.contains("Размещение завершено", true) || text.contains("Процедура завершена", true) -> "Закупка завершена"
    text.contains("Работа комиссии", true) -> "Работа комиссии"
    text.contains("Подача заявок", true) -> "Подача заявок"
    else -> ""
}

private suspend fun enrichTenders(items: List<TenderItem>): List<TenderItem> = withContext(Dispatchers.IO) {
    // ЕИС нестабильна при массовых параллельных запросах: ограничиваем нагрузку.
    val gate = kotlinx.coroutines.sync.Semaphore(3)
    items.map { item ->
        async {
            gate.acquire()
            try { fetchNoticeXml(item) } finally { gate.release() }
        }
    }.awaitAll()
}

private suspend fun searchEis(keyword: String, laws: List<String>, direction: String, region: String, stages: Set<String>): List<TenderItem> = withContext(Dispatchers.IO) {
    if (laws.isEmpty()) throw IllegalArgumentException("Выбери хотя бы один закон: 44-ФЗ или 223-ФЗ")
    if (stages.isEmpty()) throw IllegalArgumentException("Выбери хотя бы один этап закупки")
    val regionId = resolveRegionId(region)
    val all = mutableListOf<TenderItem>()
    val errors = mutableListOf<String>()
    laws.forEach { law ->
        // HTML search can return a partial page. Keep all parsed cards, then
        // independently merge the public RSS feed instead of using it only on zero.
        try {
            for (page in 1..10) {
                val batch = parseSearchResults(fetchEisHtml(eisUrl(keyword, law, page, regionId, stages)), law, direction)
                all += batch
                if (batch.size < 50) break
            }
        } catch (e: Exception) {
            errors += "$law HTML: ${e.message ?: "ошибка соединения"}"
        }
        try {
            all += readFeed(eisRssUrl(keyword, law), law, direction)
        } catch (e: Exception) {
            errors += "$law RSS: ${e.message ?: "ошибка RSS"}"
        }
    }
    if (all.isEmpty() && errors.isNotEmpty()) throw IllegalStateException(errors.joinToString("\n"))
    val unique = all.distinctBy { it.id }
    // Список сразу получает поля из RSS/HTML; детали дозагружаем ограниченной пачкой.
    val enrichedCount = minOf(unique.size, 150)
    val enriched = enrichTenders(unique.take(enrichedCount))
    val combined = enriched + unique.drop(enrichedCount)
    // If EIS did not expose a region identifier, do not silently discard
    // notices whose region is not yet parsed from the public card.
    if (region != "Вся Россия" && regionId.isBlank()) {
        val needle = region.trim().lowercase()
        return@withContext combined.filter {
            val knownRegion = it.region.isNotBlank() || it.address.isNotBlank()
            !knownRegion || it.region.lowercase().contains(needle) ||
                it.address.lowercase().contains(needle) ||
                it.description.lowercase().contains(needle)
        }
    }
    combined
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VovaTenderScreen(openUrl: (String) -> Unit) {
    var direction by remember { mutableStateOf("Охрана") }
    var keyword by remember { mutableStateOf("охрана") }
    var region by remember { mutableStateOf("Сахалинская область") }
    var regionExpanded by remember { mutableStateOf(false) }
    var selectedStages by remember { mutableStateOf(setOf("Подача заявок", "Работа комиссии", "Закупка завершена", "Закупка отменена")) }
    var fz44 by remember { mutableStateOf(true) }
    var fz223 by remember { mutableStateOf(true) }
    var loading by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("Выбери направление и нажми «Найти закупки». Поиск выполняется по открытым страницам ЕИС.") }
    var items by remember { mutableStateOf<List<TenderItem>>(emptyList()) }
    var error by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val blue = Color(0xFF1769D2)

    MaterialTheme(colorScheme = lightColorScheme(primary = blue, background = Color(0xFFF5F8FD), surface = Color.White)) {
        Scaffold(
            topBar = {
                TopAppBar(title = {
                    Column {
                        Text("VOVA TENDER", fontWeight = FontWeight.Black, color = Color(0xFF142B50))
                        Text("МОНИТОРИНГ ЗАКУПОК", fontSize = 10.sp, color = Color(0xFF60758F))
                    }
                })
            }
        ) { padding ->
            LazyColumn(
                modifier = Modifier.fillMaxSize().background(Color(0xFFF5F8FD)).padding(padding),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Spacer(Modifier.height(2.dp))
                Text("Поиск по ЕИС", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Охрана", "Уборка").forEach { item ->
                        FilterChip(
                            selected = direction == item,
                            onClick = {
                                direction = item
                                keyword = if (item == "Охрана") "охрана" else "уборка помещений"
                            },
                            label = { Text(item) }
                        )
                    }
                }
                OutlinedTextField(
                    value = keyword, onValueChange = { keyword = it },
                    modifier = Modifier.fillMaxWidth(), label = { Text("Ключевые слова") }, singleLine = true
                )
                ExposedDropdownMenuBox(
                    expanded = regionExpanded,
                    onExpandedChange = { regionExpanded = !regionExpanded }
                ) {
                    OutlinedTextField(
                        value = region,
                        onValueChange = {},
                        readOnly = true,
                        modifier = Modifier.menuAnchor().fillMaxWidth(),
                        label = { Text("Регион") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = regionExpanded) },
                        singleLine = true
                    )
                    ExposedDropdownMenu(
                        expanded = regionExpanded,
                        onDismissRequest = { regionExpanded = false }
                    ) {
                        eisRegions.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(option) },
                                onClick = { region = option; regionExpanded = false }
                            )
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = fz44, onCheckedChange = { fz44 = it }); Text("44-ФЗ")
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = fz223, onCheckedChange = { fz223 = it }); Text("223-ФЗ")
                    }
                }
                Text("Этап закупки", fontWeight = FontWeight.SemiBold)
                Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                    listOf("Подача заявок", "Работа комиссии", "Закупка завершена", "Закупка отменена").forEach { stage ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = stage in selectedStages, onCheckedChange = { checked ->
                                selectedStages = if (checked) selectedStages + stage else selectedStages - stage
                            })
                            Text(stage)
                        }
                    }
                }
                Button(
                    onClick = {
                        if (keyword.isBlank()) error = "Введи ключевые слова для поиска"
                        else {
                            loading = true; error = ""; status = "Подключаюсь к ЕИС и загружаю результаты…"
                            scope.launch {
                                try {
                                    val laws = buildList { if (fz44) add("44-ФЗ"); if (fz223) add("223-ФЗ") }
                                    val found = searchEis(keyword.trim(), laws, direction, region, selectedStages)
                                    items = found
                                    val knownCustomers = found.count { it.customer.isNotBlank() }
                                    val knownDeadlines = found.count { it.deadline.isNotBlank() }
                                    status = "Найдено: ${found.size}. Данные карточек дополнительно загружены из ЕИС. Заказчик указан у ${knownCustomers}, срок подачи — у ${knownDeadlines}."
                                    if (items.isEmpty()) status += " Попробуй изменить запрос или регион."
                                } catch (e: Exception) {
                                    error = e.message ?: "Не удалось выполнить поиск"; status = "Поиск не завершён."
                                } finally { loading = false }
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    enabled = !loading, shape = RoundedCornerShape(14.dp)
                ) {
                    if (loading) {
                        CircularProgressIndicator(Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp)); Text("Ищу в ЕИС…")
                    } else Text("НАЙТИ ЗАКУПКИ", fontWeight = FontWeight.Bold)
                }
                Text(status, style = MaterialTheme.typography.bodySmall, color = Color(0xFF526783))
                if (error.isNotBlank()) Card(colors = CardDefaults.cardColors(containerColor = Color(0xFFFFEEEE))) {
                    Text(error, Modifier.padding(12.dp), color = Color(0xFF9C2525))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Результаты", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.weight(1f)); Text("${items.size}", color = blue, fontWeight = FontWeight.Bold)
                }
                if (items.isEmpty() && !loading) {
                    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Пока нет результатов", fontWeight = FontWeight.SemiBold)
                            Text("Запусти поиск. Если ЕИС ограничивает соединение или недоступна из сети телефона, приложение покажет ошибку.", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                        }
                    }
                }
                    }
                }
                items(items, key = { it.id }) { tender ->
                        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    SuggestionChip(onClick = {}, label = { Text(tender.law) })
                                    Text(tender.direction, color = blue, style = MaterialTheme.typography.labelMedium)
                                }
                                Text(tender.subject, fontWeight = FontWeight.SemiBold)
                                if (tender.customer.isNotBlank()) Text("Заказчик: ${tender.customer}", style = MaterialTheme.typography.bodyMedium)
                                else Text("Заказчик: уточняется в карточке ЕИС", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                                if (tender.price.isNotBlank()) Text("Начальная цена: ${tender.price}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                if (tender.region.isNotBlank()) Text("Регион: ${tender.region}", style = MaterialTheme.typography.bodySmall)
                                if (tender.address.isNotBlank()) Text("Место оказания услуг / поставки: ${tender.address}", style = MaterialTheme.typography.bodySmall)
                                Text("Опубликовано: ${tender.published.ifBlank { "нет данных" }}", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                                Text("Подача заявок до: ${tender.deadline.ifBlank { "нет данных в карточке" }}", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                                if (tender.platform.isNotBlank()) Text("Площадка: ${tender.platform}", style = MaterialTheme.typography.bodySmall)
                                Text("Этап: ${tender.stage.ifBlank { "не удалось определить по открытым данным ЕИС" }}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                if (tender.procurementNumber.isNotBlank()) Text("№ извещения: ${tender.procurementNumber}", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                                if (tender.link.isNotBlank()) TextButton(onClick = { openUrl(tender.link) }) { Text("Открыть закупку в ЕИС") }
                            }
                        }
                }
            }
        }
    }
}
