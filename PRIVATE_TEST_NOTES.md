# Private test build notes

<!--
Private test notes: what's changed on dev since the last private test build (Build Private Test
App). Every change gets the same line here AND in TEST_NOTES.md. When the "What changed" box is
left empty, the private test build uses this list (headings with nothing under them are left out)
and then removes the lines it used, so the next one only shows what's new since. Typing in the box
uses the box instead and leaves this file alone.

How to write a change (the app shows it with a Simple / Advanced choice):
- **Short title.** What it means for the person using the app, in plain English.
  - Indented lines are the Advanced part: how it works, limits, what caused a bug.
Keep every item on one line.
-->

## Live TV

## Recordings

## Faster and lighter

## Sports

## Other

- **Free-Tube keeps playing when you leave the app.** The video shrinks to a small window over your other apps, and the sound goes on with the screen off. A notification has play, next and previous.
  - Pick Small window, Sound only or Pause under When you leave the app in the Free-Tube settings. Closing the small window pauses the video. Autoplay goes on with the screen off, and only the sound is downloaded while the picture can't be seen. Shorts stop with the screen off. The phone must allow picture-in-picture for the app, else you get the sound.
- **The app is now called Starfish Entertainment.** It has your new logo, icon and name. It installs over the app you have, so your profiles, downloads and settings stay.
  - Under the icon it says Starfish. "Nuvio" stays where it means a Nuvio account, library or server, and in the credits. There is one icon now, so the choice of icon colors is gone from Settings. A home screen shortcut may need a moment to show the new icon.
- **A new start-up animation.** The starfish flies in on its propeller, lands and shows its name. The propeller keeps turning until the app is ready.
  - It takes about two seconds and replaces the loading circle. With the phone's animations switched off, the starfish stands still.
- **Ratings on every saved poster.** Saved titles in the Library show the same ratings as their details page, the first three in the order you set.
  - Until now only some posters had ratings, because an add-on had drawn them on the picture. Such a poster is swapped for a plain one, so all look the same. It needs MDBList ratings to be on, and can be turned off there with Ratings on Library posters. Titles saved only with a Kitsu or AniList id can't be looked up.
