"""Read a time of a source, the way the app reads it.

The Ibero feed writes its times in two different ways: as "11/01/2026 02:58:56"
and as "10/31/2026 22:55:55". The first is the day before the month in the
time of Greenwich, the second is the month before the day in the time of the
server. A reader that does not know the zone and the order of the day and the
month has to try every reading and keep the one that lies closest to the
moment of the observation. That is what the app does, and this is the same
rule in the language of the measurement.
"""
import datetime
import re


def _resolve(text, observed):
    text = (text or "").strip()
    if not text:
        return 0, 0
    if re.fullmatch(r"[0-9]{10,14}", text):
        number = int(text)
        return (number if len(text) > 10 else number * 1000), 0
    # A time with a zone of its own.
    iso = re.match(r"^(\d{4})-(\d{2})-(\d{2})[T ](\d{2}):(\d{2})(?::(\d{2}))?"
                   r"(?:\.\d+)?(Z|[+-]\d{2}:?\d{2})?$", text)
    if iso:
        year, month, day, hour, minute = (int(iso.group(i)) for i in range(1, 6))
        second = int(iso.group(6) or 0)
        zone = iso.group(7)
        naive = datetime.datetime(year, month, day, hour, minute, second)
        if zone:
            if zone == "Z":
                offset = datetime.timedelta(0)
            else:
                sign = 1 if zone[0] == "+" else -1
                clean = zone[1:].replace(":", "")
                offset = sign * datetime.timedelta(hours=int(clean[:2]), minutes=int(clean[2:4]))
            return int((naive - offset).replace(tzinfo=datetime.timezone.utc).timestamp()), 0
    # A date with the day and the month, and a time without a zone.
    parts = re.match(r"^(\d{1,2})[/.-](\d{1,2})[/.-](\d{4})\s+(\d{1,2}):(\d{2})(?::(\d{2}))?$", text)
    if not parts:
        return 0, 0
    first, second_num, year = int(parts.group(1)), int(parts.group(2)), int(parts.group(3))
    hour, minute = int(parts.group(4)), int(parts.group(5))
    second = int(parts.group(6) or 0)
    orders = []
    if first > 12:
        orders.append((first, second_num))
    elif second_num > 12:
        orders.append((second_num, first))
    else:
        orders.append((first, second_num))
        orders.append((second_num, first))
    best, best_distance, runner_up = 0, None, None
    for day, month in orders:
        if month < 1 or month > 12 or day < 1 or day > 31:
            continue
        for offset_hours in range(-12, 15):
            try:
                naive = datetime.datetime(year, month, day, hour, minute, second)
            except ValueError:
                continue
            zone = datetime.timezone(datetime.timedelta(hours=offset_hours))
            millis = int(naive.replace(tzinfo=zone).timestamp() * 1000)
            distance = abs(millis - observed)
            if millis > observed + 10 * 60 * 1000:
                distance += 20 * 60 * 1000
            if distance > 36 * 60 * 60 * 1000:
                distance += 36 * 60 * 60 * 1000
            if best_distance is None or distance < best_distance:
                runner_up = best_distance if best else runner_up
                best_distance = distance
                best = millis
            elif millis != best and (runner_up is None or distance < runner_up):
                runner_up = distance
    return best, (runner_up or 0)


def resolve(text, observed_epoch_seconds):
    millis, ambiguity = _resolve(text, int(observed_epoch_seconds * 1000))
    return millis / 1000.0, ambiguity / 1000.0
