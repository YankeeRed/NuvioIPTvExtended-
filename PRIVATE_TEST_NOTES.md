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

- **One row per channel when you search.** With Group duplicate channels on, searching the guide or Live TV shows each channel once as well. Its other copies are under Backups in the player.
  - The switch is in Settings › Live TV › Channel display. It worked on the lists but not on search results. Channels with different names, like a 24/7 channel of one show, stay apart.
- **The language filter understands country tags.** Pick English in the guide's Channel filters and channels tagged with another country ("DE: Cartoon Network", or a group called "ES | Kids") are gone.
  - It only read a language that was written out, so nearly every channel counted as unknown. It now looks at the country in the channel's name, its group and its guide id.
  - A channel that says nothing about its country stays unless you turn off Include channels with unknown language. A country is a good guess, not a promise: a channel from Canada shows under English and French.
- **Data usage survives updates.** The page no longer starts from zero after an update, and the days that were lost come back.
  - After an update the app can run for a moment without its screen. What it counted then was saved over everything from before, because the saved numbers hadn't been opened yet. They are opened first now, and saving can't be cut off halfway.
  - Your phone keeps its own count for about three months. The lost days are filled in from that, once, under "Everything else": the phone knows how much the app used, not for what.
- **Your shows lead Continue watching on All.** A show always comes first, with at most one podcast or video between two shows. The rest of those are at the end of the row.
  - The row was sorted by time only, so a few recent videos pushed every show out of view. It also stayed on the first podcast when the shows loaded a moment later.
- **TV channels are under Live, not Series.** Rows of add-ons with channels and games, like American Football, are on Home › Live now (and still on All).
  - Add-ons call channels "tv", which some others use for shows. A "tv" title with a show's own id stays under Series. The same goes for the pages of search results.
- **More of the TV guide is filled in.** Channels called just ABC, CBS, Fox, NBC or CW, and names that differ a little from the guide's, get their programmes.
  - Guides list a network by its stations ("ABC 7 Detroit"), so a channel called "ABC" matched nothing. It now takes one station, New York or another eastern one first. Network shows are right, local news can differ. If your channel is another city's, pick the station with Assign EPG.
  - "Bloomberg" and "Bloomberg TV", or "C-SPAN 1" and "C-SPAN", count as the same channel when nothing fits better. HBO and HBO West don't.
  - A channel still needs to be in one of your guides. Settings › Live TV › Guides says how many channels have no programmes, and that is where you add another guide link.
- **Artists in the Music library all open the artist's profile.** The first page of the library shows artists and playlists; albums are under Albums.
  - The tiles that opened a plain list of songs were albums between the artists. On an album you can now tap the artist's name to go to the profile.
  - An artist whose page isn't found by name is now looked up through one of your songs, so fewer end at "No page found".
