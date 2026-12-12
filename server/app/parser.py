from __future__ import annotations

_PLACEHOLDER_MARKERS = (
    "идёт поиск",
    "идет поиск",
    "поиск",
    "загрузка",
    "подождите",
    "обработка",
    "searching",
    "loading",
    "please wait",
    "⏳",
    "🔎",
)


import re

_TIME_SUFFIX_RE = re.compile(r"\n\s*(?:edited\s+)?\d{1,2}:\d{2}(?:\s*[AP]M)?\s*$", re.IGNORECASE)


def clean_message_text(raw: str, meta_texts: list[str] | None = None) -> str:
    """Normalize non-breaking spaces and strip trailing Telegram MessageMeta timestamps."""
    text = raw.replace("\u00a0", " ").strip()
    if not text:
        return ""
    if meta_texts:
        for meta in meta_texts:
            m = meta.replace("\u00a0", " ").strip()
            if m and text.endswith(m):
                text = text[: -len(m)].rstrip()
    text = _TIME_SUFFIX_RE.sub("", text).strip()
    return text


def normalize_phone(raw: str) -> str:
    """Normalize phone string to E.164-like '+<digits>' or empty string if no digits."""
    digits = "".join(ch for ch in raw if ch.isdigit())
    return f"+{digits}" if digits else ""


def normalize_bot_username(raw: str) -> str:
    """Normalize bot handle or t.me URL to bare username."""
    value = raw.strip()
    for prefix in ("https://t.me/", "http://t.me/", "t.me/"):
        if value.lower().startswith(prefix):
            value = value[len(prefix) :]
            break
    value = value.lstrip("@")
    for sep in ("?", "/"):
        if sep in value:
            value = value.split(sep, 1)[0]
    return value.strip()


def is_placeholder_reply(text: str) -> bool:
    """Return True if text is a short transient status message from a bot."""
    cleaned = text.strip().lower()
    if not cleaned:
        return True
    if len(cleaned) >= 120:
        return False
    return any(marker in cleaned for marker in _PLACEHOLDER_MARKERS)


def extract_new_replies(before_texts: list[str], after_texts: list[str]) -> list[str]:
    """Return incoming messages added or edited compared to the pre-send snapshot."""
    before = [t.strip() for t in before_texts if t and t.strip()]
    after = [t.strip() for t in after_texts if t and t.strip()]
    if not after:
        return []
    if not before:
        return after

    # Check if the tail of `before` matches a prefix/slice inside `after` (messages appended).
    max_overlap = min(len(before), len(after))
    for k in range(max_overlap, 0, -1):
        if before[-k:] == after[:k]:
            return after[k:]
        # Also handle the case where Telegram kept earlier messages + edited the last one
        for start in range(len(after) - k + 1):
            if after[start : start + k] == before[-k:]:
                tail = after[start + k :]
                if tail:
                    return tail

    # Fallback: same list length (or longer) where an item changed in place (e.g. edited reply)
    common = min(len(before), len(after))
    diff_start = common
    for idx in range(common):
        if before[idx] != after[idx]:
            diff_start = idx
            break
    if diff_start < len(after):
        return after[diff_start:]
    return []
