---
title: Christmas Song Bingo
sidebar_position: 2.5
---

# Christmas Song Bingo

Bingo with song titles instead of numbers. Everybody plays on their own phone, tablet or computer, on the same home network.

## Who you need

- At least **3 players**, the host included. There is no maximum.
- **One referee** besides them, who is not the host, holds no card and calls the songs.
- A **list of at least 20 different songs**, and something outside the game to play or sing them.

## How to play

1. The **host** opens the game, chooses a name under **Create a room** and shares the room code or the invitation link.
2. Everyone else enters the code and a name under **Join a room**.
3. The host writes the song list, one title per line, and presses **Save list**.
4. The host chooses the referee, presses **Set referee** and then **Start game**. Each player gets a card with 9 songs.
5. The **referee** plays, sings or says a song and then taps its title, so that everyone sees it. **Undo last song** takes back a mistake; prizes already won stay.
6. **Players** tap the songs on their card to mark them, and tap again to unmark.
7. Press **Line** when a row is complete, or **Bingo** when the whole card is. If you do not notice, the game calls for you after 5 seconds.
8. The referee sees whether each call is valid and presses **Confirm verdict**. The draw waits meanwhile.

### Prizes and scores

- Each round has one **line** (a horizontal row, 1 point) and one **bingo** (the whole card, 3 points). The first valid call wins.
- A wrong call means no more calls until the next song.
- The bingo ends the round. The scoreboard adds up all rounds; the host presses **Next round** or **Finish game**.

### When a phone loses the connection

Keep the screen on and the browser open. A locked phone disconnects.

| Who | What happens |
|---|---|
| Player | Back within 30 seconds: carries on. Later: plays again from the next round. |
| Referee | The draw stops until they return, or the host appoints someone who is not playing. That person may join with the code just for this. |
| Host | Back within 60 seconds: carries on. Later: the room is closed for everyone. |

After reloading the page you are back in your room. If you closed the tab, open it again in the same browser and join with the same code and name.

## Run it on the home network (Windows)

One computer runs the game. It and all the phones must be on the same network (the same Wi-Fi, not a guest network).

### 1. Install once

Install [Node.js](https://nodejs.org) 22 or later and a JDK 25 (for example [Amazon Corretto 25](https://aws.amazon.com/corretto/)). Then, in the project folder:

```powershell
npm install
```

### 2. Start the API

The API needs `JAVA_HOME` to point to Java 25. In PowerShell, adjusting the folder to the version you installed:

```powershell
$env:JAVA_HOME = "C:\Program Files\Amazon Corretto\jdk25.0.2_10"
npm run api
```

This setting only lasts for that window. Leave the window open.

### 3. Start the web app for the network

In a second window:

```powershell
npx nx serve web --configuration=lan
```

The plain `npm start` only listens on the computer itself, so phones cannot reach it.

### 4. Allow it through the firewall

The first time, Windows may ask whether to allow **Node.js**: allow it on **private networks** only. Check that your home Wi-Fi is set as a private network (Settings → Network & internet → your Wi-Fi → Private network).

If it did not ask and phones cannot connect, run this once in a PowerShell window opened **as administrator**:

```powershell
New-NetFirewallRule -DisplayName "Christmas Games" -Direction Inbound -Protocol TCP -LocalPort 4200 -Action Allow -Profile Private
```

Only port 4200 is needed. Phones reach the API through the web app, so do not open port 8080.

### 5. Open it with the computer's address

```powershell
ipconfig
```

Look for the **IPv4 Address** of your Wi-Fi or Ethernet adapter (not of a virtual one, such as VirtualBox or WSL), for example `192.168.1.20`. Then open `http://192.168.1.20:4200` on **every device, the host computer included**.

Do not use `http://localhost:4200` to create the room: an invitation link with `localhost` does not work on other devices, and the game will tell you so.

### When you finish

Press `Ctrl+C` in both windows. Rooms and scores are kept in memory only, so they are gone.

The game is meant for your own home network: it uses plain HTTP and the development server. Do not expose it to the internet.

## Manual check

Automated tests do not cover real devices. Before playing with the family, run this once with **three phones or tablets as players and one more device as referee**, using a phone, a tablet and a desktop computer among them.

### A full game

- [ ] Every device opens the game at the computer's network address.
- [ ] The invitation link opens with the code already filled in.
- [ ] Opening the game at `localhost` and creating a room shows the network address warning instead of a link.
- [ ] Songs, marks, calls and scores appear on the other devices within a couple of seconds.
- [ ] A line, a bingo, a wrong call and an automatic call behave as described above.
- [ ] A new round and finishing the game work.

### Connection

- [ ] Lock a player's phone for under 30 seconds: the card and marks are still there.
- [ ] Lock it for over 30 seconds: it plays again from the next round.
- [ ] Lock the referee's phone: the others are told, and the host can appoint a stand-in.
- [ ] Lock the host's phone for over 60 seconds: everyone is told the room is closed.
- [ ] Reload a page: it returns to the room.

### Accessibility and layout

- [ ] At 320px wide (the smallest phone) nothing scrolls sideways and all 9 titles are readable, long ones included.
- [ ] Portrait and landscape are usable on phone and tablet.
- [ ] A whole game can be played with the keyboard only, and the focus is always visible.
- [ ] A screen reader (TalkBack, VoiceOver or NVDA) announces new songs, calls and results.
- [ ] Marked and winning songs can be told apart without color.
- [ ] Text and controls have enough contrast in light and dark themes.
- [ ] With reduced motion turned on, nothing animates.
- [ ] Text zoomed to 200% stays usable.
