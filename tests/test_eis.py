from app.eis import _parse_feed, build_rss_url


def test_build_rss_url_encodes_keyword():
    url = build_rss_url("уборка помещений")
    assert url.startswith("https://zakupki.gov.ru/epz/order/extendedsearch/rss.html?")
    assert "searchString=" in url


def test_parse_rss_item_with_explicit_law():
    xml = """<?xml version="1.0"?>
    <rss version="2.0"><channel><item>
      <title>Оказание услуг по охране объектов по 44-ФЗ</title>
      <link>https://zakupki.gov.ru/epz/order/notice/zk44/view/common-info.html?regNumber=0123456789012345678</link>
      <guid>0123456789012345678</guid>
      <description>Начальная цена контракта: 1 250 000,00 руб.</description>
      <pubDate>Mon, 14 Dec 2026 10:00:00 +0000</pubDate>
    </item></channel></rss>"""
    records = _parse_feed(xml)
    assert len(records) == 1
    assert records[0].law == "44-FZ"
    assert records[0].external_id == "0123456789012345678"
    assert records[0].title.startswith("Оказание услуг")


def test_unknown_law_is_preserved_without_guessing():
    xml = """<rss><channel><item>
      <title>Уборка помещений</title><link>https://zakupki.gov.ru/item/1</link>
      <guid>1</guid><description>Услуги клининга</description>
    </item></channel></rss>"""
    records = _parse_feed(xml)
    assert len(records) == 1
    assert records[0].law == "UNKNOWN"
