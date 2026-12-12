from app.parser import (
    clean_message_text,
    extract_new_replies,
    is_placeholder_reply,
    normalize_bot_username,
    normalize_phone,
)


def test_clean_message_text():
    raw = "├ Телефон:\u00a079991234567\n├ Оператор:\u00a0Скартел\n17:33"
    assert clean_message_text(raw, ["17:33"]) == "├ Телефон: 79991234567\n├ Оператор: Скартел"
    assert clean_message_text("Оператор: МТС\n09:05") == "Оператор: МТС"
    assert clean_message_text("   ") == ""


def test_normalize_phone():
    assert normalize_phone("+7 (999) 123-45-67") == "+79991234567"
    assert normalize_phone("89991234567") == "+89991234567"
    assert normalize_phone("Неизвестный номер") == ""


def test_normalize_bot_username():
    assert normalize_bot_username(" @sherlockproject_robot ") == "sherlockproject_robot"
    assert normalize_bot_username("https://t.me/Leak_Osinten_Robot?start=1") == "Leak_Osinten_Robot"
    assert normalize_bot_username("t.me/MetaAngelBot/") == "MetaAngelBot"


def test_is_placeholder_reply():
    assert is_placeholder_reply("")
    assert is_placeholder_reply("⏳ Идёт поиск...")
    assert is_placeholder_reply("Searching database, please wait")
    assert not is_placeholder_reply("Оператор: МТС\nРегион: Москва")
    long_text = "Поиск " + ("данные " * 30)
    assert not is_placeholder_reply(long_text)


def test_extract_new_replies_handles_appended_and_edited():
    assert extract_new_replies(["old1", "old2"], ["old1", "old2", "new1"]) == ["new1"]
    assert extract_new_replies(["old1", "Идёт поиск..."], ["old1", "Полный отчёт"]) == ["Полный отчёт"]
    assert extract_new_replies(["old1", "old2"], ["old1", "old2"]) == []
    assert extract_new_replies([], ["first"]) == ["first"]
