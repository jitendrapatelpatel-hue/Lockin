================================================================================
lockd - Study Focus & Distraction Blocker (Android Beta)
================================================================================

lockd is a study focus timer and distraction blocker built for Android.
It helps students reclaim focus time by combining a reliable background timer,
user-selected app blocking, Shorts/Reels blocking, 18+ SafeSearch filtering,
smart scheduling, analytics, and study groups.

--------------------------------------------------------------------------------
FEATURES
--------------------------------------------------------------------------------

1. Focus Timer
   - Modes: Countdown Timer, Pomodoro (custom focus/break cycles), and Stopwatch
   - Runs reliably in the background with foreground service support
   - XP is awarded only after a focus session completes fully
   - Subject tagging and daily study goal tracking

2. Three Focus Modes
   - Strict: 0m access to your selected blocked apps (1.25x XP)
   - Moderate: 30m/day limit on your selected blocked apps (1.0x XP)
   - Flexible: No daily limit, mindful nudges (0.85x XP)

3. Customizable App Blocker
   - No apps or games are pre-blocked at startup
   - Choose exact apps directly from your phone via "Pick Phone Apps"
   - Master ON/OFF switch for instant control
   - Split-screen and floating window (PiP) bypass protection in Strict Mode

4. Shorts, Reels & Notification Guards
   - Blocks YouTube Shorts, Instagram Reels, Snapchat Spotlight, and
     Facebook Reels
   - Regular YouTube videos and ads play without interruption
   - Optional Social Notification Blocker to silence distracting pings

5. 18+ Website & Google SafeSearch Filter
   - Automatically enforces SafeSearch (safe=active) on Google Search
   - Filters 18+ search queries across Google, Bing, DuckDuckGo, and Yahoo
   - Blocks known adult websites and custom blocked domains while keeping
     normal websites open
   - Includes a Private DNS tip (family.cloudflare-dns.com) for system-wide
     protection

6. Smart Schedule Planner
   - Weekly calendar strip with repeating daily/weekly study routines
   - Suggests study schedules based on your preferred study time and days
   - Time-locked Start button: scheduled sessions cannot be started before
     their scheduled day and time window

7. Focus Audio & Themes
   - Offline built-in ambient audio: Tide, Brain.fm, Focus@Will, Portal,
     MyNoise, A Soft Murmur, Lofi Girl, and Chillhop Music
   - Live volume slider
   - Multiple themes: Obsidian, Midnight, Forest, Amber, and Light Paper

8. Analytics & 10 Achievements
   - Persistent study tracking that continues accurately across sessions
   - Daily/weekly insights, streaks, and subject breakdown
   - 10 progress-tracked study achievements

9. Social, Leaderboard & Study Groups
   - Google Sign-In with custom display name prompt for leaderboards
   - Weekly challenges, study groups, and friend leaderboard tracking

10. Onboarding & Permissions Setup
    - Personalized intro quiz covering exam prep, study habits, distractions,
      screen time, preferred study time, and daily study goal
    - Guided permissions setup screen with live Granted status indicators

11. Home-Screen Widget
    - Quick access to your streak and focus guard status

--------------------------------------------------------------------------------
PERMISSIONS USED
--------------------------------------------------------------------------------

- Accessibility Service: Detects Shorts/Reels, 18+ sites, Google SafeSearch
  status, and apps you choose to block
- Usage Access: Tracks study analytics and daily app usage limits
- Post Notifications (Android 13+): Displays timer progress and reminders
- Notification Listener Access: Optional; silences social/blocked app alerts
- Ignore Battery Optimizations: Keeps background focus timer and guard active
- Device Admin (Optional): Helps prevent uninstall/disable during strict focus

--------------------------------------------------------------------------------
TECH STACK
--------------------------------------------------------------------------------

- Platform: Android (Kotlin + Jetpack Compose + Material Design 3)
- Architecture: MVVM with StateFlow and Kotlin Coroutines
- Backend: Firebase Authentication (Google Sign-In via Credential Manager)
  and Cloud Firestore
- Audio: Offline stereo procedural AudioTrack synthesizer
- Local Storage: SharedPreferences for blocker config, schedules, and analytics

--------------------------------------------------------------------------------
BUILD & SETUP
--------------------------------------------------------------------------------

1. Open the project in Android Studio.
2. Ensure Firebase is configured (app/google-services.json and
   firebase_applet_config.xml).
3. Build and install on an Android device running Android 7.0 (API 24) or newer.
4. Sign in with Google, finish the intro quiz, grant the requested permissions,
   and open Block -> Pick Phone Apps to choose apps to block.

--------------------------------------------------------------------------------
BETA NOTES
--------------------------------------------------------------------------------

This is a beta release. Please test permissions, Shorts/18+ filtering,
background timer completion, and scheduled start locks on your device and
report any issues or feedback for upcoming improvements.
