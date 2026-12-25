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
- **Lock downloads.** Lock a show, an episode or a film in Downloads and "Remove after watching" leaves it alone.
  - Use the lock button on a show's page in Downloads, or press and hold one download and choose Lock. A small lock shows on what is locked.
  - Only episodes that Smart downloads saved are ever removed by themselves. Films and what you downloaded by hand always stay.
- **Smart downloads over mobile data.** Settings › Downloads › "Download over" chooses between Wi-Fi only (as before) and Wi-Fi and mobile data.
  - This is about Smart downloads. "Only on Wi-Fi" for all downloads still wins when it's on.
- **Download the next episode while you watch.** Pick a percentage under "Download next episode at", and the next episode starts downloading once you've watched that much. Off until you pick one.
  - Choices: 10, 25, 50, 75 or 90 percent. It uses the same file size limit, preferred sources and Wi-Fi choice as Smart downloads, and works even when "Download next episodes" is off.
  - Nuvio checks about once a minute while an episode plays. An episode that's already downloaded isn't downloaded again.
- **Smart downloads work while the app is closed.** New episodes can be waiting for you without opening Nuvio first. Turn it off with "Also while the app is closed".
  - It needs "Download next episodes" to be on. Android runs it about every 6 hours, when the battery isn't low and the phone has space, and may delay it. It follows the shows Home's Continue Watching had when you last opened the app.
  - Sources that are only a torrent are skipped then, because only the open app can start the VPN for them.
- **English dub alerts work with the VPN on.** They used to stay silent while Nuvio's VPN was switched on.
  - In the streams modes the check runs as normal. In Full app mode it waits until the VPN is connected, so nothing goes out unprotected.
- **Tells you when TorBox is done.** Add a torrent to TorBox from Search all, and Nuvio sends a notification when its files are ready. Tap it to download or play them.
  - While Nuvio is open it asks TorBox every 30 seconds, otherwise about every 15 minutes, and only while something is being fetched. It gives up after a week.
  - Without permission for notifications you only see the message inside the app.
- **Sleep timer.** A new button in the player pauses the video after 15 to 90 minutes, or at the end of the episode.
  - It's behind the arrow at the end of the player's buttons; the wrench can move it. It keeps counting in the small player and through the next episodes. "At the end of this episode" also stops the next one from starting by itself.
- **Try next source.** When a source doesn't play, the error screen has a button that tries another one, so you don't have to go back and pick again.
  - It takes the first source you haven't tried that your filters let through, up to 5 per tap, and keeps your place in the video. Torrents that need your phone to share are left out, and it's not there for Live TV or watch parties.
- **Backup file.** Save your watch history and your torrent site setup to a file, and restore them on a new phone. It's in Insights › History, and in Settings › Advanced.
  - Restoring adds to what is there; nothing is deleted or doubled. API keys are only put in the file if you turn that on, so keep such a file private. It's done by hand, not automatically.
- **Read the update notes again.** About › What's new shows what changed in the version you have.
  - The notes are kept when you download an update in the app. Otherwise they come from GitHub, where notes of builds older than a week are deleted.
