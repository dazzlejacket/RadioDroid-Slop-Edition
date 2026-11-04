# The scheduled recording

RadioDroid can record a show by itself. You tell the app which station to
record, when the show begins, how long it lasts, and the app takes the
recording while the phone lies on the table — no screen, no button, no
music in the room.

This page says how to use it, what the words on the screen mean, and what
the app cannot do yet.

---

## 1. Making a schedule

Open **Scheduled recordings** in the navigation of the app and press
**Add a recording**.

The editor asks for:

| the field | what it means |
|---|---|
| **The station** | The station of your favourites that is to be recorded. The list shows the favourites of the user; a station has to be a favourite before it can be scheduled. |
| **The name of the recording** | Optional. When you give a name, it becomes the name of the file of the recording, so that you find the show of last week by the name of the show. |
| **The time of the day** | The moment at which the show begins. The recording begins at that minute. |
| **The length in minutes** | How long the recording runs. |
| **How it repeats** | *Only once*, *every day*, or *on the days of the week*. |
| **The day of the recording** | Asked only for a schedule that happens once. |
| **The days of the week** | Asked only for a schedule that repeats on the days of the week. |
| **The seconds before the show** | Optional. The recording begins this many seconds before the show, so that the first words are in the file. |
| **The seconds after the show** | Optional. The recording runs this many seconds longer. |
| **The recording is armed** | A schedule that is not armed is kept, but it does not record. |

Press **Save**. The schedule appears in the list with the moment at which it
fires next.

**Record now** begins the recording at once, without a schedule and without
an alarm. It is the same recording that a schedule makes: a separate
connection to the station, a file of its own, and nothing that disturbs the
music you are listening to.

---

## 2. What happens when the show begins

The app arms an alarm of the system for the moment of the show. The alarm
wakes the phone, even when the phone sleeps, and the app starts a service
in the background. The service opens a second connection to the station,
writes the audio into a file of its own, and shows a notification with the
name of the station and how much of the recording is left.

The notification has a button **Stop**. Pressing it ends the recording and
the file is kept as it is.

Nothing of the scheduled recording plays anything: there is no audio output
and no request for the audio focus, so a scheduled recording never
interrupts the music of the user. The player of the app and the recorder of
the schedule are two separate things.

---

## 3. The words on the screen

| the word | what it means |
|---|---|
| **The recording runs at the moment.** | The schedule is being recorded right now. |
| **The last recording was made.** | The recording ran for its whole time. |
| **The last recording has a gap: the stream broke.** | The recording is there, but the station stopped sending for a moment and the file has a hole in it. |
| **The last recording was missed: the alarm came too late.** | The alarm of the system came more than ten minutes after the show had begun, so there was nothing to record. |
| **The last recording was put back: another recording was running.** | Another recording was still running when this one was to begin. This one waits and tries again in five minutes. |
| **The last recording was stopped by hand.** | You pressed **Stop** in the notification. |
| **The last recording failed.** | The recording could not be begun at all — for example when the system refused to start the service in the background. |
| **The recording has not begun yet.** | The schedule has never fired. |
| **Switched off** | The schedule is not armed. |
| **Next: …** | The moment at which the schedule fires next. |
| **The file: …** | The name of the file of the last recording, so that you can find it again. |

---

## 4. Where the recording goes

The recording is written into the library of the media of the phone, in the
folder **Recordings**, like every other recording of the app. The name of
the file carries the name of the programme, the artist and the title of the
song when the station reports them, and the date and the time.

A recording that was cut short — the phone ran out of battery, the app was
killed — is published at the next start of the app, so that the file is not
lost.

The recordings of a schedule are **not** written into the history of the
app. The history of the app belongs to the stations that you listen to; a
recording that the app makes by itself stays a recording and does not
become a row of the history.

---

## 5. The songs of a recording

While the recording runs, the app reads the name of the song that the
station sends and writes it down with the moment at which it begins. When
the recording ends, the list is written into a file of its own next to the
recording, in the folder **Recordings**:

```
Show (2026-11-04_02-07-00).mp3
Show (2026-11-04_02-07-00).mp3.cue
```

The file is a **cue sheet** — the way that a player that knows the songs of
a file is told about them. It looks like this:

```
REM GENRE RadioDroid
FILE "Show (2026-11-04_02-07-00).mp3" WAVE
  TRACK 01 AUDIO
    TITLE "Money"
    PERFORMER "Pink Floyd"
    INDEX 01 00:00:00
  TRACK 02 AUDIO
    TITLE "Us and Them"
    PERFORMER "Pink Floyd"
    INDEX 01 00:03:00
```

A player that knows a cue sheet shows the songs of the recording and lets
you go to any of them. A player that does not know one plays the recording
as it is.

A recording of a station that sends no name has no cue sheet: there would
be nothing to write. The list of the songs is **not** a recording, and the
app does not show it in the list of the recordings.

---

## 6. Two rules of the recording

**One recording at a time.** When a schedule fires while another recording
runs, the second one waits and tries again in five minutes. The app does
not record two shows at the same moment.

**The exactness of the alarm.** Android lets an app set an exact alarm only
with a right that the user has to grant. The app asks for it and warns you
when it does not have it: a recording can then begin a few minutes late.
The alarm of the system is used in that case, and the system shows its icon
in the status bar while the recording waits.

---

## 6. What the app cannot do yet

These are honest gaps, not promises:

* **The recording has no list of the songs in it.** The app reads the
  metadata of the station while it records, but the songs of the recording
  are not written into the file yet, and there is no list of them on the
  screen. The timeline of the recording is the next part of the work.
* **A missed recording is not remembered as a list.** The app keeps what
  happened the last time for every schedule, and the version 6 of the
  database has a table of the history of the firings, but the screen of the
  schedules does not show that list yet.
* **A schedule that fires while the phone is off cannot be detected.** The
  alarm of the system does not fire when the phone is switched off, and the
  app does not know afterwards that it has missed a show. The schedules are
  armed again when the phone starts.
* **A station that sends a playlist (HLS) cannot be recorded.** The editor
  says so when you choose such a station.
* **The recording is not written with the tags of the song.** The file
  carries the name of the programme and the time, and the songs of the
  recording are not in the tags of the file.
* **The app may be killed in the middle of a recording.** The service asks
  the system to bring it back, and the recording then goes on for the time
  that is left. If the system does not bring it back, the file is published
  at the next start of the app, with a hole in it.
