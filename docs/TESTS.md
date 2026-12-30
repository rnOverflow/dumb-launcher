# Tests

## Unit tests

Versions up to 3.2 were rebuilt from this repository's history, and their unit tests were run again:

| Version | Unit tests | Passed |
|---|---|---|
| 1.0 | 5 | 5 |
| 1.1 | 10 | 10 |
| 2.0 | 13 | 13 |
| 2.1 | 18 | 18 |
| 3.0 | 24 | 24 |
| 3.1 | 26 | 26 |
| 3.2 | 34 | 34 |
| 3.3 | 38 | 38 |
| 3.4 | 41 | 41 |

## On the emulator

Scripts tapped and swiped through the app on an Android emulator and checked what was on the screen. The lists below are checks that passed. Some failed at first, either because of a bug, which was then fixed, or because the script was wrong.

### 1.1

- Picked apps stay in view, can be dragged into order, and keep it after a restart
- Logging a day, filling in missed days, and streaks
- The next day starts unticked, with history kept
- Search, rename, hide and show hidden apps
- The 10-second wait can't be skipped
- The button makes it the home app, then disappears

<table>
<tr><td align="center"><img src="tests/1.1/dragged_to_top.png" width="170" alt="Last app dragged to the top"></td><td align="center"><img src="tests/1.1/typing_with_keyboard.png" width="170" alt="Typing with the keyboard open"></td><td align="center"><img src="tests/1.1/small_screen_home.png" width="170" alt="Small screen, large text"></td><td align="center"><img src="tests/1.1/small_screen_tracker.png" width="170" alt="Small screen tracker"></td></tr>
<tr><td align="center">Last app dragged to the top</td><td align="center">Typing with the keyboard open</td><td align="center">Small screen, large text</td><td align="center">Small screen tracker</td></tr>
</table>

### 2.0

- One tap logs today and the streak goes from 5 to 6
- A missed day can be logged, and a habit renamed and recoloured
- To-dos can be added, ticked and cleared, and notes survive a restart
- The focus timer rings while the phone is locked and logs its 15 minutes once

<table>
<tr><td align="center"><img src="tests/2.0/habit_renamed_recoloured.png" width="170" alt="Habit renamed and recoloured"></td><td align="center"><img src="tests/2.0/focus_logged_once.png" width="170" alt="15 minutes logged once"></td><td align="center"><img src="tests/2.0/small_screen_focus.png" width="170" alt="Small screen focus"></td><td align="center"><img src="tests/2.0/small_screen_tracker.png" width="170" alt="Small screen tracker"></td></tr>
<tr><td align="center">Habit renamed and recoloured</td><td align="center">15 minutes logged once</td><td align="center">Small screen focus</td><td align="center">Small screen tracker</td></tr>
</table>

### 2.1

- Each lock shows a new quote, also when another app is open
- Turning quotes off gives back the normal lock screen
- A dated to-do shows on its day and not on others
- A page keeps its note and widgets after a restart, and cancelling a widget adds nothing

<table>
<tr><td align="center"><img src="tests/2.1/widget_list.png" width="170" alt="Choosing a widget"></td><td align="center"><img src="tests/2.1/widget_permission.png" width="170" alt="Android asks first"></td><td align="center"><img src="tests/2.1/blocks_reordered.png" width="170" alt="Widgets reordered"></td><td align="center"><img src="tests/2.1/shown_on_calendar.png" width="170" alt="To-do on the calendar"></td></tr>
<tr><td align="center">Choosing a widget</td><td align="center">Android asks first</td><td align="center">Widgets reordered</td><td align="center">To-do on the calendar</td></tr>
</table>

### 3.0

- The flip clock comes up when the phone is locked sideways, and not when it is upright, lying flat or in a pocket
- Standing the phone up, a tap or the power button closes the clock, and on battery it closes after 10 minutes
- The evening can have its own mood
- Countdowns can be added and deleted

<table>
<tr><td align="center"><img src="tests/3.0/countdown_added.png" width="170" alt="Countdown added"></td><td align="center"><img src="tests/3.0/large_text_home.png" width="170" alt="Small screen, large text"></td><td align="center"><img src="tests/3.0/large_text_mood.png" width="170" alt="Moods, large text"></td><td align="center"><img src="tests/3.0/wait_screen_light.png" width="170" alt="Wait screen, light"></td></tr>
<tr><td align="center">Countdown added</td><td align="center">Small screen, large text</td><td align="center">Moods, large text</td><td align="center">Wait screen, light</td></tr>
</table>

<table>
<tr><td align="center"><img src="tests/3.0/sideways_tracker.png" width="400" alt="Tracker, sideways"></td><td align="center"><img src="tests/3.0/sideways_calendar.png" width="400" alt="Calendar, sideways"></td></tr>
<tr><td align="center">Tracker, sideways</td><td align="center">Calendar, sideways</td></tr>
</table>

### 3.1

- Refusing calendar access keeps the page working
- Timed, all-day, repeating, multi-day and overnight events show correctly
- New events are saved to the chosen calendar, and only calendars you can edit are offered
- A change made in another app shows up

<table>
<tr><td align="center"><img src="tests/3.1/before_connecting.png" width="170" alt="Before connecting"></td><td align="center"><img src="tests/3.1/permission_asked.png" width="170" alt="Android asks first"></td><td align="center"><img src="tests/3.1/event_time_picker.png" width="170" alt="Picking a time"></td><td align="center"><img src="tests/3.1/quote_behind_5_notifications.png" width="170" alt="Five notifications (see limits)"></td></tr>
<tr><td align="center">Before connecting</td><td align="center">Android asks first</td><td align="center">Picking a time</td><td align="center">Five notifications (see limits)</td></tr>
</table>

<table>
<tr><td align="center"><img src="tests/3.1/sideways_calendar.png" width="400" alt="Calendar, sideways"></td></tr>
<tr><td align="center">Calendar, sideways</td></tr>
</table>

### 3.2

- Every gesture opens its app, one tap on empty space does nothing, and swipes still work
- Your own quotes take turns with the rest, about 1 lock in 4
- Finished to-dos are counted, and unticking takes them back
- Restoring a backup asks first and brings everything back, and a wrong file changes nothing
- Home extras can be turned off and on
- The flip clock's brightness follows the light: 2% in the dark, 5% at 10 lux, 14% at 100 lux, 30% at 1000 lux

<table>
<tr><td align="center"><img src="tests/3.2/gestures_set.png" width="170" alt="Gestures set"></td><td align="center"><img src="tests/3.2/restore_asks_first.png" width="170" alt="Restore asks first"></td><td align="center"><img src="tests/3.2/extras_off.png" width="170" alt="Home extras off"></td><td align="center"><img src="tests/3.2/sunday_reminder.png" width="170" alt="Sunday reminder"></td></tr>
<tr><td align="center">Gestures set</td><td align="center">Restore asks first</td><td align="center">Home extras off</td><td align="center">Sunday reminder</td></tr>
</table>

<table>
<tr><td align="center"><img src="tests/3.2/last_week.png" width="170" alt="Last week"></td><td align="center"><img src="tests/3.2/small_screen_large_text.png" width="170" alt="Small screen, large text"></td></tr>
<tr><td align="center">Last week</td><td align="center">Small screen, large text</td></tr>
</table>

<table>
<tr><td align="center"><img src="tests/3.2/small_screen_sideways.png" width="400" alt="Small screen, sideways, large text (see limits)"></td></tr>
<tr><td align="center">Small screen, sideways, large text (see limits)</td></tr>
</table>

### 3.3

- Logging on works over a lock screen with a PIN, without unlocking, and the phone stays locked afterwards
- The wake-up time can be moved back in steps of 5 minutes
- After logging off it doesn't ask for 4 hours, and "not yet" puts it off for an hour
- A ringing alarm and the flip clock show on top of the question
- A forgotten day ends after exactly 24 hours, and the question is back at once
- To-dos, habits and focus time count towards the day, and unticking takes them back
- App time matched Android's own record
- The quote stays the same from lock to lock and changes at midnight, and your own words show up on the lock screen
- Saving and restoring a backup keeps every day

<table>
<tr><td align="center"><img src="tests/3.3/before_app_access.png" width="170" alt="Before app access is allowed"></td><td align="center"><img src="tests/3.3/alarm_on_top.png" width="170" alt="An alarm shows on top"></td><td align="center"><img src="tests/3.3/forgot_to_log_off.png" width="170" alt="Forgot to log off"></td><td align="center"><img src="tests/3.3/small_screen_home.png" width="170" alt="Small screen, large text"></td></tr>
<tr><td align="center">Before app access is allowed</td><td align="center">An alarm shows on top</td><td align="center">Forgot to log off</td><td align="center">Small screen, large text</td></tr>
</table>

<table>
<tr><td align="center"><img src="tests/3.3/light_day.png" width="170" alt="Your day in a light mood"></td></tr>
<tr><td align="center">Your day in a light mood</td></tr>
</table>

<table>
<tr><td align="center"><img src="tests/3.3/sideways_home.png" width="400" alt="Home, sideways"></td></tr>
<tr><td align="center">Home, sideways</td></tr>
</table>

### 3.4

- After a day without logging off, last used at 11:10 PM, the question is up at 6:15 AM, and yesterday ends at 11:10 PM
- Looking at the lock screen at 2:55 AM doesn't count as using the phone
- The question also comes on time when Android is in deep sleep
- "My day isn't over" keeps the day going and puts the question off for an hour
- The main goal can be set over the lock screen or on the home page, and logging off asks about it unless it is ticked
- An app over its limit waits 30 seconds, and one under it opens at once
- A limit without app access asks for it, and doesn't hold the app back until then
- The averages match the example days they were worked out from, and tapping a day opens that day
- Restoring a backup from 3.3 also brings the new chart. This failed at first and was fixed
- Home extras turn on and off, and the home page fits a small screen with large text

<table>
<tr><td align="center"><img src="tests/3.4/ended_at_last_use.png" width="170" alt="Ended at last use"></td><td align="center"><img src="tests/3.4/over_the_limit.png" width="170" alt="Over the limit"></td><td align="center"><img src="tests/3.4/limit_needs_access.png" width="170" alt="A limit needs app access"></td><td align="center"><img src="tests/3.4/home_settings.png" width="170" alt="What home shows"></td></tr>
<tr><td align="center">Ended at last use</td><td align="center">Over the limit</td><td align="center">A limit needs app access</td><td align="center">What home shows</td></tr>
</table>

<table>
<tr><td align="center"><img src="tests/3.4/light_month.png" width="170" alt="A month in a light mood"></td><td align="center"><img src="tests/3.4/small_screen_home.png" width="170" alt="Small screen, large text"></td></tr>
<tr><td align="center">A month in a light mood</td><td align="center">Small screen, large text</td></tr>
</table>

<table>
<tr><td align="center"><img src="tests/3.4/sideways_home.png" width="400" alt="Home, sideways"></td></tr>
<tr><td align="center">Home, sideways</td></tr>
</table>

## Known limits

- Not tested yet: a real phone, a real Google account and a real light sensor. The emulator used a stand-in calendar and made-up light levels.
- App time was only tested over a few minutes, not a whole day of real use.
- Someone who doesn't touch their phone for 4 hours in the evening is asked whether they are up. "My day isn't over" answers that.
- With five or more notifications on the lock screen, they can cover the quote's first line.
- On a very small phone held sideways with large text, the end of the greeting is cut off.

The events, habits and names in the photos are made up.
