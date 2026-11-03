# The evidence of the recordings of the phase 4

The two folders hold the same stream, recorded before and after the fix of the
metadata of an icy stream.

## `before-the-fix/`

These are the files that the app wrote **before** the fix of §1.11 of the
report. The rule of the upstream took the metadata of the stream out of the
bytes, but it kept the number of the metadata bytes that were still to be
skipped when a read of the connection ended inside a metadata block. The next
read then skipped that many bytes of the **audio**, and the frames of the
file did not fit together any more.

The files are read with `scripts/inspect-audio.py` of the workspace:

```
Phase_4_Icy_-_Rad_2026-11-01_11-52.mp3
  614689 bytes
  the audio breaks at the byte 834 of 614689
  2 whole frames of mpeg audio
  the file holds bytes that are not audio
```

```
Phase_4_Icy_-_Rad_2026-11-02_09-01.mp3
  2028978 bytes
  the audio breaks at the byte 5421 of 2028978
  13 whole frames of mpeg audio
  the file holds bytes that are not audio
```

The first frame is whole, and the second frame is already broken. A player
that reads such a file hears a noise and stops after a second.

## `after-the-fix/`

This is the file that the app writes now, with the same stream:

```
Phase_4_Icy_-_Rad_2026-11-02_22-29.mp3
  613824 bytes
  1472 whole frames of mpeg audio
  38452 ms of audio
  the frames cover 613824 of 613824 bytes
  the file holds whole frames of audio
```

613,824 bytes are **exactly** 1,472 frames of 417 bytes. Every frame of the
stream is in the file, and the frames fit together.
