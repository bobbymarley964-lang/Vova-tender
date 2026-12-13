package ru.vova.tender

import android.content.Intent
import android.net.Uri
import android.os.Bundle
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

private data class TenderItem(
    val id: String,
    val title: String,
    val link: String,
    val description: String,
    val published: String,
    val law: String,
    val direction: String
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { VovaTenderScreen { url -> startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } }
    }
}

private fun feedUrl(keyword: String, law: String): String {
    val encoded = URLEncoder.encode(keyword, "UTF-8")
    val lawParam = if (law == "44-ФЗ") "fz44" else "fz223"
    return "https://zakupki.gov.ru/epz/order/extendedsearch/rss.html?searchString=$encoded&morphology=on&pageNumber=1&$lawParam=on"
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
                    val value = parser.text?.trim().orEmpty()
                    when (tag) {
                        "title" -> title += value
                        "link" -> if (link.isBlank()) link = value
                        "guid", "id" -> guid += value
                        "description", "summary", "content" -> description += value
                        "pubdate", "published", "updated" -> published += value
                    }
                }
                XmlPullParser.END_TAG -> {
                    val end = parser.name.lowercase()
                    if ((end == "item" || end == "entry") && inItem) {
                        val identity = guid.ifBlank { link }.ifBlank { title }
                        if (title.isNotBlank()) result.add(
                            TenderItem(identity, title, link, description, published, law, direction)
                        )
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

private suspend fun searchEis(keyword: String, laws: List<String>, direction: String): List<TenderItem> =
    withContext(Dispatchers.IO) {
        if (laws.isEmpty()) throw IllegalArgumentException("Выбери хотя бы один закон: 44-ФЗ или 223-ФЗ")
        val all = mutableListOf<TenderItem>()
        val errors = mutableListOf<String>()
        laws.forEach { law ->
            try {
                all += readFeed(feedUrl(keyword, law), if (law == "44-ФЗ") "44-FZ" else "223-FZ", direction)
            } catch (e: Exception) {
                errors += "$law: ${e.message ?: "ошибка соединения"}"
            }
        }
        if (all.isEmpty() && errors.isNotEmpty()) throw IllegalStateException(errors.joinToString("\n"))
        all.distinctBy { it.id }
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VovaTenderScreen(openUrl: (String) -> Unit) {
    var direction by remember { mutableStateOf("Охрана") }
    var keyword by remember { mutableStateOf("охрана") }
    var region by remember { mutableStateOf("Вся Россия") }
    var fz44 by remember { mutableStateOf(true) }
    var fz223 by remember { mutableStateOf(true) }
    var loading by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("Выбери направление и нажми «Найти закупки». Поиск выполняется в публичной RSS-ленте ЕИС.") }
    var items by remember { mutableStateOf<List<TenderItem>>(emptyList()) }
    var error by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val blue = Color(0xFF1769D2)

    MaterialTheme(colorScheme = lightColorScheme(primary = blue, background = Color(0xFFF5F8FD), surface = Color.White)) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text("VOVA TENDER", fontWeight = FontWeight.Black, color = Color(0xFF142B50))
                            Text("МОНИТОРИНГ ЗАКУПОК", fontSize = 10.sp, color = Color(0xFF60758F))
                        }
                    }
                )
            }
        ) { padding ->
            Column(
                Modifier.fillMaxSize().background(Color(0xFFF5F8FD)).padding(padding).padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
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
                    value = keyword,
                    onValueChange = { keyword = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Ключевые слова") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = region,
                    onValueChange = { region = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Регион (фильтр в результатах)") },
                    singleLine = true
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = fz44, onCheckedChange = { fz44 = it })
                        Text("44-ФЗ")
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = fz223, onCheckedChange = { fz223 = it })
                        Text("223-ФЗ")
                    }
                }
                Button(
                    onClick = {
                        if (keyword.isBlank()) {
                            error = "Введи ключевые слова для поиска"
                        } else {
                            loading = true
                            error = ""
                            status = "Подключаюсь к ЕИС и загружаю результаты…"
                            scope.launch {
                                try {
                                    val laws = buildList {
                                        if (fz44) add("44-ФЗ")
                                        if (fz223) add("223-ФЗ")
                                    }
                                    val found = searchEis(keyword.trim(), laws, direction)
                                    items = if (region.isBlank() || region.equals("Вся Россия", true)) found
                                    else found.filter { (it.title + " " + it.description).contains(region, true) }
                                    status = "Получено записей: ${found.size}. Показано: ${items.size}. Источник: публичный RSS ЕИС."
                                    if (items.isEmpty()) status += " Попробуй изменить запрос или регион."
                                } catch (e: Exception) {
                                    error = e.message ?: "Не удалось выполнить поиск"
                                    status = "Поиск не завершён."
                                } finally {
                                    loading = false
                                }
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    enabled = !loading,
                    shape = RoundedCornerShape(14.dp)
                ) {
                    if (loading) {
                        CircularProgressIndicator(Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp))
                        Text("Ищу в ЕИС…")
                    } else Text("НАЙТИ ЗАКУПКИ", fontWeight = FontWeight.Bold)
                }
                Text(status, style = MaterialTheme.typography.bodySmall, color = Color(0xFF526783))
                if (error.isNotBlank()) {
                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFFFFEEEE))) {
                        Text(error, Modifier.padding(12.dp), color = Color(0xFF9C2525))
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Результаты", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.weight(1f))
                    Text("${items.size}", color = blue, fontWeight = FontWeight.Bold)
                }
                if (items.isEmpty() && !loading) {
                    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Пока нет результатов", fontWeight = FontWeight.SemiBold)
                            Text("Запусти поиск. Если ЕИС ограничивает соединение или недоступна из сети телефона, приложение покажет ошибку.", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                        }
                    }
                }
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 20.dp)
                ) {
                    items(items, key = { it.id }) { tender ->
                        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    SuggestionChip(onClick = {}, label = { Text(tender.law) })
                                    Text(tender.direction, color = blue, style = MaterialTheme.typography.labelMedium)
                                }
                                Text(tender.title, fontWeight = FontWeight.SemiBold)
                                if (tender.published.isNotBlank()) Text("Опубликовано: ${tender.published}", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                                if (tender.description.isNotBlank()) Text(tender.description.take(420), style = MaterialTheme.typography.bodySmall, color = Color(0xFF526783))
                                if (tender.link.isNotBlank()) TextButton(onClick = { openUrl(tender.link) }) { Text("Открыть закупку в ЕИС") }
                            }
                        }
                    }
                }
            }
        }
    }
}
