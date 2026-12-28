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
- **Create your own saga: better answers and fewer missing OVAs.** The app now gives Gemini's better model enough time, and finds OVAs your add-ons list under another name.
  - The better model was cut off after one minute without a word, and then the light one answered with a shorter list. It now gets two and a half minutes, so making a saga can take longer.
  - When Gemini is busy, the app waits a moment and tries again. The light model now thinks before it answers, too.
  - An OVA under another name is found by its year, when your add-on lists only one for that year. The KonoSuba OVA of 2017 is one.
  - When the light model has to answer, OVAs it left out are added from your add-on, but only for years without another film on the list. If you wrote a wish, nothing is added.
- **Being signed out no longer erases your setup.** Your sagas, the ones you deleted, the Gemini key, torrent sites, AniList, Curio, watch history and Home rows stay on the phone.
  - These are only kept on the phone, so no server could bring them back. The app used to erase them each time it was signed out, also when the login was lost by itself.
  - Signing out yourself now asks whether to keep them. Turn that off when someone else will use the phone. Deleting your account still removes everything.
  - A single odd error from a server no longer signs you out: the app first checks that the login is really gone.
