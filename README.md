# Art Tutor

A desktop app for learning to paint from YouTube tutorials. It turns a video
into a set of clean, cropped, straightened pictures of the painting at each
stage, and shows them beside the original and the finished painting.

Java 17, Swing with FlatLaf. Making tutorials needs `yt-dlp` and `ffmpeg`
(`brew install yt-dlp ffmpeg`); looking at them needs neither.

## Run

    art                      # the last workspace and tutorial
    art ~/projects/watercolor                        # a workspace
    art ~/projects/watercolor/tutorials/lighthouse   # one tutorial

`art-deploy-app` builds and installs it to `~/softwares/bin/ArtTutor-1.0`.
From the source: `mvn package`, then unpack `target/ArtTutor-1.0-bin.tar.gz`
and run its `arttutor` script. `mvn test` runs the tests.

## Looking at a tutorial

| Key | |
|---|---|
| Space | Play / pause |
| ← → | Previous / next stage; also ↑ ↓ when the frames are on the left or right |
| Home, End | First / last stage |
| [ ] | Faster / slower (5 s to 0.25 s per picture); also ↑ ↓ when the frames are at the top or bottom |
| O, F | Show the original / final painting; again to go back to the stage |
| L | Layer stack on / off. In it: , and . take a pane off or put one on, T turns to the front and back, S shows only this pane, H hides it |
| G | Grid on / off; its colour and number of squares are in the display's header |
| B | Bookmark the current stage, or remove its bookmark |
| Delete | Delete the current stage, after asking |
| P | Show or hide the small picture windows |
| V | Play the video from the picture on display; again to go back |
| Z | Focus zone: drag over a part of the picture; again for the whole picture |
| + − 0 | Zoom in / out / show the whole picture (or pinch, or ⌘ and scroll) |
| ⇧⌘↩ | Display over the whole window |
| ⌘1 ⌘2 ⌘3 | Show or hide Tutorials, Paintings, Display; ⇧⌘0 restores all three |

- **Panes**: each header has minimise (to a strip at the side), maximise /
  restore, and hide. Drag the dividers to resize, including the one beside the
  thumbnails, which grow with their list. The last button under the thumbnails puts
  them on the right, bottom, left or top.
- **Layer stack**: L, or the button with three layers, shows the paint added at each stage as panes of glass standing one behind
  the other over the sketch. Drag to turn the stack (⇧-drag to move it, pinch or ⌘-scroll to zoom; "Reset view" puts it back at its first angle, place and size); from the front the panes lie
  on each other and give the painting. You stand on one pane, and those above it are off: scroll, step, play, or drag the orange
  marker in the strip underneath to walk through the deck. The grey marker takes off panes at the bottom. "Above" hides, outlines or
  lifts apart the panes over you. The sketch stays at the
  left, and the panes are added to the right of it. The axes at the bottom right turn with the
  stack: drag them to turn it, click the end of one to look along it, or double-click between them to reset the view. "Fade" sets how long a pane takes to come or go. Panes are one per stage or one per group; right-click one to split it into its stages, merge
  it with the one below or with its section, hide it or see it alone. To merge several, click the first in the strip, ⇧-click the last,
  and press "Merge" (M). "Merge finished sections" makes one pane of a group as soon as you are past it, and "Keep apart" leaves only
  the latest panes standing apart, with all before them merged into one; when fewer than that are still to come, they join it one by one, until all are one. The panes are worked out the first time and kept in the tutorial's `panes` folder,
  which "Free up space…" can remove. To see the painting from the front as well, right-click the stack and open the front view in a
  small window, or press the button with three layers in a small window you have. It shows the real picture of the stage you are at,
  and moves on with you.
- **Paint added**: with the layer stack off, the same window shows the reverse: only the paint added at the stage on display, over a
  faint grey copy of what was there before. Right-click a stage on display and open it in a small window, or press the button with
  three layers in a small window you have; right-click that window to have the paint on white instead.
- **Small picture windows**: right-click any picture, or press the button with a
  plus, to open it in a small window over the display. Open as many as you like;
  each has its own picture, place and zoom. Drag a window to move it, or its edges
  to resize it. Point at it for buttons to show the original, the final painting or
  a bookmark, and to zoom, reset and close; once zoomed in, drag the picture to
  move about in it, and the bar at the top to move the window. The grid is the
  same as the display's.
- **Paintings**: the original, the sketch, the final painting and any stage you add. The buttons
  underneath show and hide each one. Drag a picture or its button to put it in another place. Right-click a thumbnail to add its stage, or to say that it is the sketch.
  Each picture can be zoomed like a small window: point at it for the buttons, or pinch, or scroll with ⌘. Once zoomed in, drag it
  to move about in it, and drag the bar at its top to put it in another place.
  Stages in the panel have a tag on their thumbnail: filled if shown there, empty if hidden. The choice is kept in
  `paintings.json` in the tutorial's folder.
- **Groups**: select thumbnails with ⇧-click (up to there) or ⌘-click (one more), right-click one of them and choose
  "Move to group", then a group or "New group…". Each stage is in one group at most. The button above the thumbnails lists
  only the groups ticked in its menu, and the arrows, Play and the bookmark buttons then keep to them. Its menu also renames and
  deletes groups; deleting one leaves its stages in the tutorial. Stages always stay in the order of the video: each group has a
  divider with its name where it begins, and again wherever it is come back to. Click a divider's arrow to collapse or expand
  what is under it, double-click its name to change it, or right-click it for more. The buttons at the top collapse or expand all.
  Groups are kept in `groups.json` in the tutorial's folder.
- **Duplicates**: "Bookmark duplicates…" (Play menu, or the button under the frames) groups neighbouring
  stages that look the same and bookmarks all but one of each, to hide or delete. A slider sets how alike they must be.
- **Bookmarks**: B marks the picture on display, or unmarks it; so does a
  right-click on a thumbnail. Marked pictures have an orange ribbon. The buttons
  under the thumbnails list only the bookmarks, hide them, or delete them all;
  the arrows and Play go through just what is listed. Bookmarks are kept in
  `bookmarks.json` in the tutorial's folder.
- **Finding a file**: right-click any picture, or several selected thumbnails, and choose "Show in Finder".
- **Deleting a stage**: Delete, or a right-click on its thumbnail. It asks first,
  and the picture goes to the Trash.
- **Toolbar**: the button in the Display's header hides or shows the row of
  buttons above the picture.
- **Video**: V, or a right-click on a thumbnail, plays the video from that
  picture's moment, in its place. Space pauses, ← → skip 10 seconds, Home goes back
  to where it started and Esc closes it. Clicking a thumbnail jumps to its moment. "Painting only" hides the table and
  palette. The last frame the video has reached is outlined in blue. N, or the button
  after +10 s, jumps to the next frame; "Stop at frames" pauses at each one.
  "Move display image with video" selects and shows each frame as the video reaches it.
  ↑ ↓, or − and + beside the time, change its speed from 0.25× to 2×.
  The windows button beside it, or the Play menu, moves the video into a small
  window over the display or a window of its own for another screen. The stages stay
  on display then; with "Follow stages" on, choosing one takes the video there too.
- **Zoom to an area**: right-click the video or the small picture window, then drag
  a box over the part to see larger.
- **Focus zone**: only the part you chose is shown, filling the display, in
  every stage, the original, the final painting and the small window. It is kept
  for each tutorial.
- **Zoom**: drag or scroll to move about. The view stays on the same spot while
  the stages change.

Every setting is saved as it is changed: layout, theme, grid, speed, zoom,
the small windows, and the stage each tutorial was left at.

## Making a tutorial (⌘N)

1. **Video**: paste the link and look it up, or choose a video file you already
   have, to copy or move into the tutorial. Check the title and folder name.
2. **Download**: best quality, then a scan with one small frame every 5 seconds.
   Frames of the video are shown while you wait.
3. **Frames**: click the ones to keep; mark the original (O), the sketch (S)
   if there is one, and the final painting (F). If the video shows no original, tick "There is no original". A frame with a hand in it can be moved by 0.2 s or 1 s.
   "Select all" keeps every frame shown, "Unselect all" keeps none, and "Undo" brings back what was kept before.
   "Mark the painting…" and drag the corners once: frames are then labelled clear or not clear,
   "Suggest frames" keeps clear ones where the painting has changed, and
   "Find nearest clear frame" moves a frame to the closest moment without a hand.
4. **Crop**: drag the corners to the painting in one stage; the app follows
   the paper through the others and marks any it is unsure of. The original and
   the final painting have edges of their own: the app looks for them, inside a
   black border or a pale mount, and you confirm each one.
5. **Create**.

The wizard can be closed at any point. An unfinished tutorial stays in the
list; click it to carry on.

## Saving space

**File › Free up space…**, or a right-click on a tutorial, moves its archive,
uncropped frames or video to the Trash. The tutorial looks the same without them.

## Files

    <workspace>/tutorials/<name>/
        tutorial.json      title, source, and each picture's file, time and crop
        frames/            the cropped pictures
        frames-original/   uncropped frames, if you chose to keep them
        source/            the video

While it is being made a tutorial has a `draft.json` and a hidden `.work`
folder instead. Other folders in the workspace are left alone.

## Code

`core` (geometry, times, the tutorial) ← `io`, `image`, `media` ← `create`
(drafts, following the paper, building) ← `model` ← `ui`.
See [docs/milestones.md](docs/milestones.md) for what is done and what might come next.
