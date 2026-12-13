from pydantic import BaseModel, Field
from typing import Optional


class Tender(BaseModel):
    source: str = "eis"
    external_id: str
    law: str
    title: str
    customer: Optional[str] = None
    region: Optional[str] = None
    price: Optional[float] = None
    published_at: Optional[str] = None
    deadline_at: Optional[str] = None
    url: Optional[str] = None
    okpd2: list[str] = Field(default_factory=list)
    description: Optional[str] = None


DEFAULT_CATEGORIES = [
    {
        "id": "security",
        "name": "Охрана",
        "enabled": True,
        "keywords": [
            "физическая охрана", "охранные услуги", "охрана объектов",
            "пропускной режим", "пост охраны", "тревожная сигнализация"
        ],
        "okpd2": []
    },
    {
        "id": "cleaning",
        "name": "Уборка помещений",
        "enabled": True,
        "keywords": [
            "уборка помещений", "уборка зданий", "комплексная уборка",
            "санитарное содержание", "уборка территории", "клининг"
        ],
        "okpd2": []
    }
]
