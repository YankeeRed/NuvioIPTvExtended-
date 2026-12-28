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
- **Sagas: see what was asked and what Gemini answered.** Create your own and the edit page of a saga have a "Gemini log" button. Tap a question to read it, and Copy to send it to someone.
  - It holds the last 10 questions: the full text Gemini got, its answer word for word, what the app kept of it, and what each title was found as in your add-ons.
  - The log stays on this device, only shows the active profile's questions, and never contains your Gemini key. Clear empties it.
- **Downloaded episodes have a badge.** On a show's page, an episode saved on your phone now has a green Downloaded badge next to its number.
  - It appears when the download is finished and goes away when you delete the episode.
  - In the list layout the badge is only the icon, because the picture is small.
- **Cloud: download the whole season or only what you haven't watched.** Download season in Library › Cloud now asks which one you want, and episodes you've seen say Watched.
  - The numbers and sizes follow your choice. Episodes already in Downloads are still skipped.
  - It is the same choice as the "Only unwatched episodes" switch where you pick a season's sources, so changing one changes the other.
- **Choose how many downloads run at the same time.** A slider in Settings › Downloads goes from 1 to 10, and all the way to the right is No limit.
  - It is for movies, shows and files, and starts at No limit, as before. The rest say "Waiting for its turn" and start by themselves in the order you added them.
  - A lower number doesn't stop downloads that are already running. NuTube videos and songs keep their own rules.
- **Best sources for a whole season.** On "Choose an episode to download", **Pick best sources** finds a source for each episode by itself. Look them over, then tap Download all.
  - The button next to it sets your preferred sources (English dub, codec, quality and more) and the biggest file. Smart downloads use the same choices.
  - Turn on "Pick when I tap an episode" there to get the best source with one tap. If a picked source doesn't start, up to three others are tried.
  - Episodes that are in Downloads already are skipped. When nothing fits your choices, the episode says so and you can pick one yourself.
- **Watched or not when you download.** Each episode in that list says if you've watched it, or how far you got. **Only unwatched episodes** skips the watched ones.
  - The switch works for Pick best sources and for the episodes saved from a season pack. You can still tap a watched episode to download it.
