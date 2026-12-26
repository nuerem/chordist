#!/usr/bin/env python3
"""Generates FretFlow 3D v2.1 datasets:

  assets/data/beginner_songs.json   - 22 structured song tutorials
  assets/data/bundled_changelog.json - offline What's New fallback notes
  assets/data/onboarding_questions.json - 5-step skill quiz + scoring rules
  assets/data/tab_samples/*.alphatex - 15 playable alphaTex exercises

Song frameworks are instructional chord progressions with original coaching
text and practice exercises. Public-domain melodies (Greensleeves,
Scarborough Fair, Spanish study) carry their traditional tunes. No verbatim
copyrighted lyrics are reproduced anywhere.

Run:  python3 tools/gen_v2_data.py
"""
import json, os

ROOT = os.path.join(os.path.dirname(__file__), "..")
DATA = os.path.join(ROOT, "app/src/main/assets/data")
SAMPLES = os.path.join(DATA, "tab_samples")
os.makedirs(SAMPLES, exist_ok=True)

def song(sid, title, style, diff, target, starter, capo, pattern, cover, xp, minutes,
         loop, sections, coaching, transitions, alpha):
    return {
        "id": sid, "title": title, "styleNote": style, "difficulty": diff,
        "targetBpm": target, "starterBpm": starter, "capo": capo,
        "strumPatternId": pattern, "coverAsset": cover, "xp": xp, "minutes": minutes,
        "progressionLoop": loop, "sections": sections,
        "coaching": coaching, "transitions": transitions, "alphaTex": alpha,
        "tempoStages": [
            {"stage": 1, "label": "Stage 1 - Ultra Slow", "bpmFactor": 0.4},
            {"stage": 2, "label": "Stage 2 - Steady", "bpmFactor": 0.65},
            {"stage": 3, "label": "Stage 3 - Full Tempo", "bpmFactor": 1.0},
        ],
    }

def sec(name, chords, bars=1):
    return {"name": name, "bars": [{"chord": c, "beats": 4} for c in chords for _ in range(bars)]}

SONGS = [
    song("chasing-cars", "Chasing Cars", "Snow Patrol style - three-chord drone pop", 1, 104, 45, 0,
         "down-quarters", "song_cover_chasing_horizon.webp", 150, 18,
         ["Aadd9", "Eadd9", "Dadd9", "F#m7"],
         [sec("Intro drone", ["Aadd9", "Eadd9", "Dadd9", "F#m7"]),
          sec("Verse", ["Aadd9", "Eadd9", "Dadd9", "F#m7"]),
          sec("Chorus lift", ["Aadd9", "Eadd9", "Dadd9", "F#m7"])],
         ["The whole song is one loop - set it and forget it. Your left hand barely moves between Aadd9 and Eadd9.",
          "Start at the 45 BPM starter mode with plain down-strums. Speed is the last ingredient, not the first.",
          "Slide the ring and pinky together as one unit between shapes; index and middle stay planted."],
         [{"from": "Aadd9", "to": "Eadd9", "anchorFinger": 2, "tip": "Fingers 2 and 3 slide one string down as a pair - the shape never breaks apart."},
          {"from": "Dadd9", "to": "F#m7", "anchorFinger": 1, "tip": "Keep the index glued to the B string while the other fingers reshape."}],
         "\\title \"Chasing Cars - Practice Drone\"\n\\tempo 60\n.\n:4 (x.6 0.5 2.4 4.3 2.2 0.1) (0.6 2.5 4.4 1.3 0.2 0.1) (x.6 x.5 0.4 2.3 3.2 2.1) (2.6 x.5 2.4 2.3 2.2 0.1)\n:4 (x.6 0.5 2.4 4.3 2.2 0.1) (0.6 2.5 4.4 1.3 0.2 0.1) (x.6 x.5 0.4 2.3 3.2 2.1) (2.6 x.5 2.4 2.3 2.2 0.1)"),
    song("riptide", "Riptide", "Vance Joy style - campfire loop", 1, 102, 50, 1,
         "island", "song_cover_island_breeze.webp", 130, 14,
         ["Am", "G", "C"],
         [sec("Verse loop", ["Am", "G", "C", "G"]), sec("Chorus", ["Am", "G", "C", "G"])],
         ["Capo 1 keeps the beloved original key; capo-free practice in Am works everywhere.",
          "Island Strum: Down, Down-Up, Up-Down-Up. Ghost the second Down with the palm edge.",
          "Change chords on the silent Up - the strumming hand never stops to wait."],
         [{"from": "Am", "to": "G", "anchorFinger": 2, "tip": "Middle finger walks from D string to low E as one motion with the ring finger."}],
         "\\title \"Riptide - Loop Practice\"\n\\tempo 72\n.\n:8 (x.6 0.5 2.4 2.3 1.2 0.1) (3.6 2.5 0.4 0.3 0.2 3.1) (x.6 3.5 2.4 0.3 1.2 0.1)"),
    song("knockin-heaven", "Knockin' on Heaven's Door", "Dylan style - the four-bar cycle", 1, 97, 48, 0,
         "down-quarters", "song_cover_knocking_rain.webp", 110, 12,
         ["G", "D", "Am", "G", "D", "C"],
         [sec("Verse", ["G", "D", "Am", "Am"]), sec("Chorus", ["G", "D", "C", "C"])],
         ["Two loops share 75% of their fingers. Learn G-D-Am first, then the C ending feels free.",
          "Keep down-strums even and round; this song forgives plain strumming and rewards steady time."],
         [{"from": "G", "to": "D", "anchorFinger": 2, "tip": "Middle finger stays on the G string side of the triangle the whole time."}],
         "\\title \"Knockin Practice Loop\"\n\\tempo 68\n.\n:4 (3.6 2.5 0.4 0.3 0.2 3.1) (x.6 x.5 0.4 2.3 3.2 2.1) (x.6 0.5 2.4 2.3 1.2 0.1) (x.6 3.5 2.4 0.3 1.2 0.1)"),
    song("zombie", "Zombie", "Cranberries style - slow-rock drive", 2, 84, 42, 0,
         "folk-ballad", "song_cover_midnight_echo.webp", 140, 16,
         ["Em", "C", "G", "D"],
         [sec("Verse", ["Em", "C", "G", "D"]), sec("Chorus", ["Em", "C", "G", "D"])],
         ["Verse palm-mute chucks make the chorus eruption feel earned. Ease off the mute at the chorus barline.",
          "Em to C is the trickiest change here - ring finger travels from D string to A string alone."],
         [{"from": "Em", "to": "C", "anchorFinger": 2, "tip": "Middle finger anchors on the D string; only the ring finger makes the trip."}],
         "\\title \"Zombie - Slow Rock Practice\"\n\\tempo 60\n.\n:4 (0.6 2.5 2.4 0.3 0.2 0.1) (x.6 3.5 2.4 0.3 1.2 0.1) (3.6 2.5 0.4 0.3 0.2 3.1) (x.6 x.5 0.4 2.3 3.2 2.1)"),
    song("wonderwall", "Wonderwall", "Oasis style - simplified open groove", 2, 96, 48, 2,
         "eighth-drive", "song_cover_wonder_road.webp", 150, 18,
         ["G", "Em7", "G", "Em7", "G", "D", "A7sus4"],
         [sec("Verse groove", ["G", "Em7", "G", "Em7"]), sec("Pre-chorus lift", ["G", "D", "A7sus4", "A7sus4"])],
         ["Simplified open shapes keep fingers 2 and 3 planted for almost the whole song - that is the secret anchor technique.",
          "Without a capo the shapes sit a tone higher; either way the groove is identical."],
         [{"from": "G", "to": "Em7", "anchorFinger": 3, "tip": "Ring finger never leaves the low E string area - lift only fingers 1 and 2."}],
         "\\title \"Wonderwall - Open Groove Practice\"\n\\tempo 72\n.\n:8 (3.6 2.5 0.4 0.3 0.2 3.1) (0.6 2.5 0.4 0.3 0.2 0.1) (3.6 2.5 0.4 0.3 0.2 3.1) (0.6 2.5 0.4 0.3 0.2 0.1)"),
    song("horse-with-no-name", "A Horse With No Name", "America style - two-chord confidence builder", 1, 88, 40, 0,
         "down-quarters", "song_cover_desert_horse.webp", 120, 12,
         ["Em", "Dadd9"],
         [sec("Whole song loop", ["Em", "Dadd9"])],
         ["Two chords. That is the entire harmonic journey - your job is groove and confidence.",
          "Dadd9 (x00232) is Dsus2 under another name; play it exactly like the lesson shape."],
         [{"from": "Em", "to": "Dadd9", "anchorFinger": 2, "tip": "Middle finger stays on the A string fret 2 for both chords."}],
         "\\title \"Horse With No Name - Two Chord Loop\"\n\\tempo 60\n.\n:4 (0.6 2.5 2.4 0.3 0.2 0.1) (x.6 0.5 2.4 4.3 2.2 0.1) (0.6 2.5 2.4 0.3 0.2 0.1) (x.6 0.5 2.4 4.3 2.2 0.1)"),
    song("stand-by-me", "Stand By Me", "Ben E. King style - doo-wop bassline", 1, 116, 58, 0,
         "eighth-drive", "song_cover_stand_tall.webp", 120, 14,
         ["C", "Am", "F", "Fmaj7", "G"],
         [sec("Full loop", ["C", "Am", "F", "G"]), sec("Turnaround", ["C", "Am", "F", "Fmaj7", "G", "G"])],
         ["The bassline walks root-5th under steady eighths. Pluck the low notes once per bar before strumming.",
          "Fmaj7 (xx3210) replaces the F barre with three relaxed fingers - use it forever in this song."],
         [{"from": "Am", "to": "Fmaj7", "anchorFinger": 1, "tip": "Index and middle keep their frets; only the ring finger rolls to the D string."}],
         "\\title \"Stand By Me - Doo Wop Practice\"\n\\tempo 80\n.\n:8 (x.6 3.5 2.4 0.3 1.2 0.1) (x.6 0.5 2.4 2.3 1.2 0.1) (1.6 3.5 3.4 2.3 1.2 1.1) (3.6 2.5 0.4 0.3 0.2 1.1)"),
    song("let-it-be", "Let It Be", "Beatles style - pop ballad walkthrough", 2, 100, 52, 0,
         "folk-ballad", "song_cover_gentle_let.webp", 140, 16,
         ["C", "G", "Am", "F"],
         [sec("Verse", ["C", "G", "Am", "F"]), sec("Refrain", ["C", "G", "Am", "F"])],
         ["Sing the bassline first: C G A F. Your fingers will know where to go before your eyes do.",
          "F as barre or Fmaj7 both work; choose the grip that lets the melody notes ring at the top."],
         [{"from": "Am", "to": "F", "anchorFinger": 1, "tip": "Index slides from B string fret 1 to a fret-1 barre anchor in one motion."}],
         "\\title \"Let It Be - Ballad Practice\"\n\\tempo 72\n.\n:4 (x.6 3.5 2.4 0.3 1.2 0.1) (3.6 2.5 0.4 0.3 0.2 3.1) (x.6 0.5 2.4 2.3 1.2 0.1) (1.6 3.5 3.4 2.3 1.2 1.1)"),
    song("brown-eyed-girl", "Brown Eyed Girl", "Van Morrison style - upbeat rhythm", 2, 140, 70, 0,
         "train-8", "song_cover_campfire_folk.webp", 130, 14,
         ["G", "C", "G", "D"],
         [sec("Verse bounce", ["G", "C", "G", "D"]), sec("Chorus", ["G", "C", "G", "D"])],
         ["Train-beat eighth notes at 70 BPM starter speed will feel frantic until the wrist loosens.",
          "Pop the G string bass note ('sha la' accents) with the thumb between strums."],
         [{"from": "C", "to": "G", "anchorFinger": 2, "tip": "Fingers 2 and 3 stay planted - the famous G-to-C shortcut in reverse."}],
         "\\title \"Brown Eyed Girl - Rhythm Practice\"\n\\tempo 96\n.\n:8 (3.6 2.5 0.4 0.3 0.2 3.1) (x.6 3.5 2.4 0.3 1.2 0.1) (3.6 2.5 0.4 0.3 0.2 3.1) (x.6 x.5 0.4 2.3 3.2 2.1)"),
    song("wish-you-were-here", "Wish You Were Here", "Pink Floyd style - open-string riff study", 3, 96, 48, 0,
         "folk-ballad", "song_cover_midnight_echo.webp", 160, 20,
         ["G", "C", "D", "Am"],
         [sec("Riff intro study", ["Em", "G"]), sec("Verse loop", ["G", "C", "D", "Am"])],
         ["The intro is three moving fingers over ringing open strings - learn it as a plucked exercise first.",
          "Keep the pinky free in the riff; every note is finger 1, 2 or 3 over open G and B strings."],
         [{"from": "C", "to": "D", "anchorFinger": 2, "tip": "Middle finger moves G string fret 2 to high E fret 2 - one hop, no hand travel."}],
         "\\title \"Wish You Were Here - Riff Study\"\n\\tempo 72\n.\n:8 3.3 0.2 2.3 0.2 0.1 2.2 0.1 3.1 0.1 2.3 0.2 0.1 (x.6 3.5 2.4 0.3 1.2 0.1)"),
    song("house-of-rising-sun", "House of the Rising Sun", "Traditional - 6/8 arpeggio ballad", 2, 100, 50, 0,
         "arpeggio-8", "song_cover_knocking_rain.webp", 150, 18,
         ["Am", "C", "D", "F", "Am", "C", "Dm", "E7"],
         [sec("Arpeggio cycle", ["Am", "C", "D", "F", "Am", "C", "Dm", "E7"])],
         ["Count 1-2-3, 4-5-6 even when the metronome says 4/4 - the feel is two triplets per bar.",
          "Voice the bass note first each bar (thumb), then let the arpeggio roll upward."],
         [{"from": "Dm", "to": "E7", "anchorFinger": 2, "tip": "Middle finger stays on the B string fret 2 across the whole study."}],
         "\\title \"House of the Rising Sun - Arpeggio Study\"\n\\tempo 72\n.\n:8 0.5 0.4 1.1 2.2 1.1 0.1 x.5 3.4 0.3 2.2 1.1 0.1 x.5 0.4 2.3 3.2 2.1 0.1 1.6 3.5 3.4 2.3 1.1 1.1"),
    song("nothing-else-matters", "Nothing Else Matters", "Metallica style - open-string intro study", 3, 60, 32, 0,
         "arpeggio-8", "song_cover_blues_alley.webp", 170, 22,
         ["Em", "G", "B7", "Am", "C", "D"],
         [sec("Intro fingerpick study", ["Em", "G", "B7", "Am"]), sec("Verse arpeggio", ["Em", "G", "B7", "Am", "C", "D"])],
         ["Beginner version: fingerpick the chord tones slowly. The melody lives on the top strings.",
          "Muting the G string in the opening shape is part of the exercise - watch the 3D marker."],
         [{"from": "Em", "to": "G", "anchorFinger": 3, "tip": "Ring finger pivots from D string to the low E string while middle stays home."}],
         "\\title \"Nothing Else Matters - Intro Study (simplified)\"\n\\tempo 50\n.\n:8 0.6 0.4 0.3 0.2 3.2 0.3 2.4 0.3 0.2 3.1 0.1 0.2"),
    song("love-yourself", "Love Yourself", "Justin Bieber style - simplified pop groove", 2, 83, 42, 0,
         "island", "song_cover_acoustic_sunrise.webp", 130, 14,
         ["Dm7", "G", "Em7", "Am7"],
         [sec("Pop loop", ["Dm7", "G", "Em7", "Am7"])],
         ["Two-finger m7 shapes make this loop nearly effortless - palm-mute the verses, open up at the chorus.",
          "The groove is a muted island strum: soft verses, brighter choruses, same fingers."],
         [{"from": "Dm7", "to": "G", "anchorFinger": 1, "tip": "Index finger on the B string fret 1 is home base for three of the four chords."}],
         "\\title \"Love Yourself - Pop Loop Practice\"\n\\tempo 66\n.\n:8 (x.6 x.5 0.4 2.3 3.2 1.1) (3.6 2.5 0.4 0.3 0.2 3.1) (0.6 2.5 0.4 0.3 0.2 0.1) (x.6 0.5 2.4 0.3 1.2 0.1)"),
    song("hallelujah", "Hallelujah", "Leonard Cohen style - gentle 6/8 picking", 2, 56, 32, 0,
         "arpeggio-8", "song_cover_autumn_arpeggio.webp", 150, 18,
         ["C", "Am", "F", "G"],
         [sec("Picking cycle", ["C", "Am", "F", "G"]), sec("Refrain lift", ["F", "G", "C", "Am"])],
         ["Six-eight means six plucks per bar: bass, then five trebles. Count in two beats of three.",
          "Let each chord ring a full bar before moving - rushing is the only real mistake here."],
         [{"from": "Am", "to": "F", "anchorFinger": 3, "tip": "Ring finger carries from the G string fret 2 down to the D string fret 3 anchor."}],
         "\\title \"Hallelujah - Gentle Picking Study\"\n\\tempo 48\n.\n:8 x.5 3.4 0.3 1.1 0.1 1.1 0.5 0.4 2.3 1.1 0.1 0.2 1.6 3.5 2.4 1.1 0.1 1.1"),
    song("perfect", "Perfect", "Ed Sheeran style - romantic waltz", 2, 102, 52, 0,
         "folk-ballad", "song_cover_gentle_let.webp", 140, 16,
         ["G", "Em", "C", "D"],
         [sec("Waltz cycle (3 beats)", ["G", "Em", "C", "D"])],
         ["This is a 3/4 waltz: ONE-two-three, ONE-two-three. Set the Loop Trainer beats to 3.",
          "Drop strums 2 and 3 softer than beat 1 - the downbeat is the heartbeat."],
         [{"from": "Em", "to": "C", "anchorFinger": 2, "tip": "Middle finger stays on D string fret 2; index is the only traveller."}],
         "\\title \"Perfect - Waltz Practice\"\n\\tempo 72\n.\n:4 (3.6 2.5 0.4 0.3 0.2 3.1) (0.6 2.5 2.4 0.3 0.2 0.1) (x.6 3.5 2.4 0.3 1.2 0.1) (x.6 x.5 0.4 2.3 3.2 2.1)"),
    song("count-on-me", "Count On Me", "Bruno Mars style - campfire ukulele-guitar classic", 1, 98, 50, 0,
         "island", "song_cover_campfire_folk.webp", 120, 14,
         ["C", "Em", "Am", "G", "F"],
         [sec("Campfire loop", ["C", "Em", "Am", "G"]), sec("Bridge tag", ["F", "G", "C", "C"])],
         ["Five open chords, one island strum. This is the song you teach a friend in ten minutes.",
          "Em to Am is a two-finger shuffle: lift, slide down one string, land."],
         [{"from": "Em", "to": "Am", "anchorFinger": 2, "tip": "Middle finger stays at fret 2, moving D string to D string in the Am grip."}],
         "\\title \"Count On Me - Campfire Practice\"\n\\tempo 72\n.\n:8 (x.6 3.5 2.4 0.3 1.2 0.1) (0.6 2.5 2.4 0.3 0.2 0.1) (x.6 0.5 2.4 2.3 1.2 0.1) (3.6 2.5 0.4 0.3 0.2 3.1)"),
    song("im-yours", "I'm Yours", "Jason Mraz style - breezy off-beat pop", 2, 105, 54, 0,
         "reggae-skank", "song_cover_island_breeze.webp", 130, 15,
         ["G", "D", "Em", "C"],
         [sec("Breezy loop", ["G", "D", "Em", "C"])],
         ["Reggae skank strums land on the off-beats - the 'and' between thumb-muted chunks.",
          "Keep the wrist loose and let the pick brush; forcing volume kills the bounce."],
         [{"from": "Em", "to": "C", "anchorFinger": 2, "tip": "Middle finger anchors the D string; ring finger alone makes the trip."}],
         "\\title \"I'm Yours - Offbeat Practice\"\n\\tempo 76\n.\n:8 (3.6 2.5 0.4 0.3 0.2 3.1) (x.6 x.5 0.4 2.3 3.2 2.1) (0.6 2.5 2.4 0.3 0.2 0.1) (x.6 3.5 2.4 0.3 1.2 0.1)"),
    song("hey-there-delilah", "Hey There Delilah", "Plain White T's style - alternating bass", 2, 100, 50, 0,
         "arpeggio-8", "song_cover_chasing_horizon.webp", 140, 16,
         ["G", "Em", "C", "D"],
         [sec("Alternating bass loop", ["G", "Em", "C", "D"])],
         ["Thumb alternates root and fifth: low notes boom on 1 and 3, fingers sparkle between.",
          "This is Travis picking's gentler cousin - keep the thumb pendulum perfectly even."],
         [{"from": "G", "to": "Em", "anchorFinger": 3, "tip": "Ring finger drops from the low E string to the D string while middle stays."}],
         "\\title \"Hey There Delilah - Alternating Bass Study\"\n\\tempo 72\n.\n:8 3.6 0.3 2.5 2.2 3.1 2.2 0.6 2.4 2.5 2.2 0.1 1.1"),
    song("hotel-california", "Hotel California", "Eagles style - simplified acoustic cycle", 3, 75, 38, 0,
         "arpeggio-8", "song_cover_desert_horse.webp", 170, 22,
         ["Am", "E7", "G", "D", "F", "C", "Dm", "E7"],
         [sec("Simplified cycle", ["Am", "E7", "G", "D", "F", "C", "Dm", "E7"])],
         ["Eight chords, descending bassline A-G-F-E-D-C-B-A - the progression walks downhill by itself.",
          "Arpeggiate at starter tempo; the full strum comes only after the downhill bass is automatic."],
         [{"from": "Am", "to": "E7", "anchorFinger": 2, "tip": "Middle finger is the shared anchor between Am and E7 on the D string."}],
         "\\title \"Hotel California - Simplified Cycle Study\"\n\\tempo 56\n.\n:8 0.5 0.4 2.3 1.1 0.1 0.2 0.6 0.4 0.3 0.2 1.1 0.1 3.6 0.4 0.3 0.2 3.1 0.2"),
    song("spanish-study", "Classical Romance / Spanish Study", "Public-domain style classical study", 3, 80, 40, 0,
         "flamenco", "song_cover_campfire_folk.webp", 160, 20,
         ["Am", "E7", "Am", "Dm", "Am", "E7", "Am"],
         [sec("Romance study", ["Am", "E7", "Am", "Dm", "Am", "E7", "Am"])],
         ["A traditional-style public-domain study in the Romance tradition: melody on top, rolling bass below.",
          "Practice the melody alone on the B and high E strings first, then add the thumb bass."],
         [{"from": "Am", "to": "E7", "anchorFinger": 2, "tip": "Middle finger stays at fret 2 on the D string through every change."}],
         "\\title \"Spanish Study - Romance Pattern (traditional)\"\n\\tempo 60\n.\n:8 0.6 0.3 1.1 0.1 1.1 2.2 0.5 1.1 0.1 1.1 0.1 2.2 0.5 3.2 0.1"),
    song("scarborough-fair", "Scarborough Fair", "Public-domain Dorian fingerstyle", 2, 72, 36, 0,
         "arpeggio-8", "song_cover_autumn_arpeggio.webp", 150, 18,
         ["Dm", "Dm", "C", "Dm"],
         [sec("Dorian melody cycle", ["Dm", "Dm", "C", "Dm"])],
         ["The traditional Dorian tune - the raised 6th (B natural over Dm) is its whole magic.",
          "Sing the melody before you play it; the fingers follow the singing voice."],
         [{"from": "Dm", "to": "C", "anchorFinger": 1, "tip": "Index finger on the B string fret 1 stays planted through the whole cycle."}],
         "\\title \"Scarborough Fair (traditional) - Dorian Study\"\n\\tempo 54\n.\n:8 2.3 0.2 1.1 0.1 2.2 3.1 0.1 3.2 2.2 0.1"),
    song("greensleeves", "Greensleeves", "Public-domain 3/4 fingerstyle study", 2, 66, 34, 0,
         "arpeggio-8", "song_cover_gentle_let.webp", 150, 18,
         ["Am", "E7", "Am", "E7"],
         [sec("3/4 melody study", ["Am", "E7", "Am", "E7", "Am"])],
         ["Three-four time: count ONE-two-three and let the melody breathe on the downbeat.",
          "Learn the famous melody phrase by phrase on the top strings, then add bass notes."],
         [{"from": "Am", "to": "E7", "anchorFinger": 2, "tip": "Middle finger anchors fret 2 on the D string for the entire study."}],
         "\\title \"Greensleeves (traditional) - 3/4 Study\"\n\\tempo 50\n.\n:8 0.3 0.2 0.1 2.1 1.1 0.1 2.4 0.3 0.2 1.1 0.1 1.1"),
]

CHANGELOG = [
    {
        "version": "2.0.1", "date": "2026-12-26", "codename": "Launch Guard",
        "groups": {
            "Bug Fixes": [
                "Fixed FileProvider roots so update installs and tab sharing no longer fail",
                "Made app startup defensive: audio warm-up, update checks and DI init can no longer crash launch",
                "Guarded the importer share action so a sharing failure shows a message instead of closing the app",
            ],
            "Improvements": [
                "Added a crash diagnostic screen with Copy Crash Log, Restart App and Clear App Data actions",
                "Repository integrity gate and emulator launch smoke test now run in CI",
            ],
            "Assets": ["No asset changes; startup paths hardened only"],
        },
    },
    {
        "version": "2.0.0", "date": "2026-12-26", "codename": "Follow-Along Studio",
        "groups": {
            "New Features": [
                "Step-by-Step Follow-Along playback with 0.20x ultra-slow speeds, freeze-on-change and look-ahead ghost previews",
                "Articulated 3D right hand with pick, down/up/mute/arpeggio/palm-mute gestures and velocity trails",
                "Beginner Songs Library: 22 structured tutorials from Chasing Cars to Greensleeves",
                "5-step Skill Assessment onboarding with a personalised 4-week roadmap on Home",
                "TikTok / video share importer: offline chord-and-beat analysis, manual timestamp tagging, and optional Gemini breakdown with your own key",
                "Interactive tab engine (alphaTab + VexFlow bundled offline) with 3D fretboard sync",
                "Mega chord database: 1,500+ voicings across five tunings from the open chords-db",
                "GitHub Releases auto-updater with in-app downloads, checksum verification and What's New history",
                "Five selectable guitar finishes and ten metallic achievement badges",
            ],
            "Improvements": [
                "Hero studio-rendered app icon across every launcher density",
                "Expanded slow-motion range down to 0.20x with pitch-preserved scheduling",
                "Mic Wait-For-Me mode that holds playback until your strum matches",
                "Open-source licenses screen with full attribution",
            ],
            "Bug Fixes": [
                "YIN tuner median smoothing now rejects octave jumps on the low E string",
                "Barre marker rendering at frets above 12 in large diagrams",
                "Loop Trainer count-in no longer drifts when tempo ramp is enabled",
            ],
            "Assets": [
                "47 new generated images: onboarding art, song covers, technique guides, finishes, badges",
                "15 playable alphaTex practice and song exercises",
                "Bundled changelog fallback for fully offline What's New",
            ],
        },
    },
    {
        "version": "1.0.1", "date": "2026-12-26", "codename": "First Fret",
        "groups": {
            "New Features": [
                "Photoreal 3D dreadnought studio with articulated left hand",
                "145 chords, 46 scales, 20 lessons, YIN chromatic tuner",
                "Loop Trainer, metronome, one-minute changes drill and TAB editor",
            ],
            "Improvements": ["Offline-first: zero accounts, zero ads, everything in one APK"],
            "Bug Fixes": ["Initial release hardening from closed beta feedback"],
            "Assets": ["Procedural PBR woods, GLB guitar and hand rig, Karplus-Strong samples"],
        },
    },
]

ONBOARDING = {
    "version": 1,
    "steps": [
        {"id": "experience", "title": "Where are you starting from?", "subtitle": "No wrong answers - this picks your first lesson.", "multiSelect": False,
         "options": [
             {"id": "never", "title": "Never Held a Guitar", "subtitle": "Absolute beginner - start at Lesson 1", "artwork": "onboard_skill_beginner.webp", "skillLevel": "ABSOLUTE_BEGINNER", "startLessonId": "l01-holding"},
             {"id": "novice", "title": "Know 2-4 Basic Chords", "subtitle": "Em, Am and friends are starting to stick", "artwork": "onboard_skill_novice.webp", "skillLevel": "NOVICE", "startLessonId": "l03-em-am"},
             {"id": "intermediate", "title": "Can Strum Full Songs", "subtitle": "Early intermediate - barre chords are next", "artwork": "onboard_skill_intermediate.webp", "skillLevel": "EARLY_INTERMEDIATE", "startLessonId": "l12-f-barre"},
             {"id": "returning", "title": "Comfortable & Coming Back", "subtitle": "Tabs, speed and songs are the goal", "artwork": "onboard_skill_intermediate.webp", "skillLevel": "INTERMEDIATE", "startLessonId": "l17-tab"},
         ]},
        {"id": "guitarType", "title": "What are you playing?", "subtitle": "We tune the 3D body tone and finish to match.", "multiSelect": False,
         "options": [
             {"id": "steel", "title": "Steel-String Acoustic", "subtitle": "Bright dreadnought voice", "artwork": "onboard_acoustic_guitar.webp", "bodyTone": "DREADNOUGHT"},
             {"id": "nylon", "title": "Classical / Nylon", "subtitle": "Warm, round and forgiving", "artwork": "onboard_electric_classical.webp", "bodyTone": "NYLON"},
             {"id": "electric", "title": "Electric or Undecided", "subtitle": "Bright folk voicing as a neutral start", "artwork": "onboard_welcome.webp", "bodyTone": "FOLK"},
         ]},
        {"id": "dominantHand", "title": "Which hand frets?", "subtitle": "Left-handed players fret with the right - we mirror the 3D view instantly.", "multiSelect": False,
         "options": [
             {"id": "right", "title": "Right-Handed Guitarist", "subtitle": "Left hand on the fretboard (standard)", "leftHanded": False},
             {"id": "left", "title": "Left-Handed Guitarist", "subtitle": "Mirror mode flips guitar, hand and camera", "leftHanded": True},
         ]},
        {"id": "dailyGoal", "title": "Your daily practice goal", "subtitle": "Small and daily beats heroic and never.", "multiSelect": False,
         "options": [
             {"id": "g5", "title": "5 minutes", "subtitle": "A song a day keeps the calluses", "dailyGoalMinutes": 5},
             {"id": "g10", "title": "10 minutes", "subtitle": "Steady starter rhythm", "dailyGoalMinutes": 10},
             {"id": "g20", "title": "20 minutes", "subtitle": "Real progress territory", "dailyGoalMinutes": 20},
             {"id": "g30", "title": "30+ minutes", "subtitle": "Roadmap will assume daily sessions", "dailyGoalMinutes": 30},
         ]},
        {"id": "focusGoals", "title": "What do you want first?", "subtitle": "Pick any - your 4-week roadmap follows these.", "multiSelect": True,
         "options": [
             {"id": "songs", "title": "Learn First Songs", "subtitle": "Chasing Cars and friends, end to end"},
             {"id": "strumming", "title": "Master Strumming", "subtitle": "Island grooves and clean rhythm"},
             {"id": "tabs", "title": "Read Guitar Tabs", "subtitle": "TAB notation fluency"},
             {"id": "barre", "title": "Barre Chords", "subtitle": "The F-chord mountain, climbed"},
             {"id": "fingerpicking", "title": "Fingerpicking", "subtitle": "P-I-M-A patterns and Travis thumb"},
             {"id": "tiktok", "title": "Import TikTok Tutorials", "subtitle": "Turn shared videos into 3D lessons"},
         ]},
    ],
    "scoring": {
        "ABSOLUTE_BEGINNER": {"firstSongId": "horse-with-no-name", "dailyTargetMinutes": 10},
        "NOVICE": {"firstSongId": "chasing-cars", "dailyTargetMinutes": 15},
        "EARLY_INTERMEDIATE": {"firstSongId": "stand-by-me", "dailyTargetMinutes": 20},
        "INTERMEDIATE": {"firstSongId": "knockin-heaven", "dailyTargetMinutes": 25},
    },
}

ALPHATEX_SAMPLES = {
    "01-campfire-arpeggio.alphatex": "\\title \"Campfire Arpeggio\"\n\\artist \"FretFlow\"\n\\tempo 72\n.\n:8 0.6 0.4 0.3 1.1 0.1 1.1 x.5 3.4 0.3 1.1 0.1 1.1 3.6 0.4 0.3 0.2 3.1 0.2\n:8 0.6 2.5 2.4 0.3 0.2 0.1 x.5 0.4 2.3 2.2 1.1 0.1\n",
    "02-island-strum.alphatex": "\\title \"Island Strum Groove\"\n\\tempo 84\n.\n:8 (3.6 2.5 0.4 0.3 0.2 3.1) (3.6 2.5 0.4 0.3 0.2 3.1) (0.6 2.5 2.4 0.3 0.2 0.1) (0.6 2.5 2.4 0.3 0.2 0.1)\n:8 (x.6 3.5 2.4 0.3 1.2 0.1) (x.6 3.5 2.4 0.3 1.2 0.1) (x.6 x.5 0.4 2.3 3.2 2.1) (x.6 x.5 0.4 2.3 3.2 2.1)\n",
    "03-pentatonic-box.alphatex": "\\title \"Minor Pentatonic Box 1 (A)\"\n\\tempo 80\n.\n:8 5.6 7.6 5.5 8.5 5.4 7.4 5.3 7.3 5.2 7.2 5.1 8.1\n:8 8.1 5.1 7.2 5.2 7.3 5.3 7.4 5.4 8.5 5.5 7.6 5.6\n",
    "04-blues-shuffle.alphatex": "\\title \"Blues Shuffle in A\"\n\\tempo 96\n.\n:8 (x.6 0.5 2.4 2.3 2.2 0.1) (x.6 0.5 2.4 2.3 2.2 0.1) (x.6 0.5 2.4 4.3 2.2 0.1) (x.6 3.5 2.4 0.3 1.2 0.1)\n",
    "05-fingerpicking-pattern.alphatex": "\\title \"P-I-M-A Rolling Pattern\"\n\\tempo 68\n.\n:8 0.5 0.4 1.1 0.1 2.3 1.1 0.5 2.4 3.1 2.3 0.2 1.1\n:8 3.6 0.4 0.3 0.2 3.1 0.2 0.5 2.4 2.3 1.1 0.1 0.1\n",
    "06-hammer-pull.alphatex": "\\title \"Hammer-Ons and Pull-Offs\"\n\\tempo 72\n.\n:8 1.1 3.1 1.1 0.1 1.1 3.1 1.1 0.1 0.2 2.2 0.2 2.2\n:8 1.1 3.1 1.1 0.1 1.1 3.1 1.1 0.1 4.4 2.4 0.4 2.4\n",
    "07-barre-positions.alphatex": "\\title \"Barre Positions F - G - A\"\n\\tempo 76\n.\n:4 (1.6 3.5 3.4 2.3 1.2 1.1) (1.6 3.5 3.4 2.3 1.2 1.1) (3.6 5.5 5.4 4.3 3.2 3.1) (3.6 5.5 5.4 4.3 3.2 3.1)\n:4 (5.6 7.5 7.4 6.3 5.2 5.1) (5.6 7.5 7.4 6.3 5.2 5.1) (x.6 0.5 2.4 2.3 2.2 0.1) (x.6 0.5 2.4 2.3 2.2 0.1)\n",
    "08-capo-shapes.alphatex": "\\title \"Capo Shapes (play at capo 2)\"\n\\tempo 80\n.\n:8 (x.6 3.5 2.4 0.3 1.2 0.1) (x.6 3.5 2.4 0.3 1.2 0.1) (3.6 2.5 0.4 0.3 0.2 3.1) (0.6 2.5 2.4 0.3 0.2 0.1)\n",
    "09-chord-tone-arpeggios.alphatex": "\\title \"Chord Tone Arpeggios C - Am - F - G\"\n\\tempo 76\n.\n:8 x.5 3.4 2.3 0.2 1.1 0.1 0.5 2.4 2.3 1.1 0.1 0.1 1.6 3.5 3.4 2.3 1.1 1.1\n:4 (3.6 2.5 0.4 0.3 0.2 3.1) (3.6 2.5 0.4 0.3 0.2 3.1)\n",
    "10-c-major-scale.alphatex": "\\title \"C Major Scale - One String and Across\"\n\\tempo 72\n.\n:8 0.3 2.3 4.3 5.3 0.2 2.2 4.2 5.2 0.1 1.1 3.1 5.1\n:8 5.1 3.1 1.1 0.1 5.2 4.2 2.2 0.2 5.3 4.3 2.3 0.3\n",
    "11-chasing-cars-exercise.alphatex": "\\title \"Chasing Cars - Drone Exercise\"\n\\tempo 60\n.\n:4 (x.6 0.5 2.4 4.3 2.2 0.1) (0.6 2.5 4.4 1.3 0.2 0.1) (x.6 x.5 0.4 2.3 3.2 2.1) (2.6 x.5 2.4 2.3 2.2 0.1)\n:4 (x.6 0.5 2.4 4.3 2.2 0.1) (0.6 2.5 4.4 1.3 0.2 0.1) (x.6 x.5 0.4 2.3 3.2 2.1) (2.6 x.5 2.4 2.3 2.2 0.1)\n",
    "12-hallelujah-exercise.alphatex": "\\title \"Hallelujah - 6/8 Picking Exercise\"\n\\tempo 48\n.\n:8 x.5 3.4 0.3 1.1 0.1 1.1 0.5 0.4 2.3 1.1 0.1 0.2 1.6 3.5 2.4 1.1 0.1 1.1\n",
    "13-wonderwall-exercise.alphatex": "\\title \"Wonderwall - Open Groove Exercise\"\n\\tempo 72\n.\n:8 (3.6 2.5 0.4 0.3 0.2 3.1) (0.6 2.5 0.4 0.3 0.2 0.1) (3.6 2.5 0.4 0.3 0.2 3.1) (3.6 3.5 0.4 0.3 0.2 3.1)\n:8 (x.6 x.5 0.4 2.3 3.2 2.1) (x.6 0.5 2.4 0.3 3.2 3.1) (x.6 0.5 2.4 0.3 3.2 3.1) (x.6 0.5 2.4 0.3 3.2 3.1)\n",
    "14-greensleeves-study.alphatex": "\\title \"Greensleeves (traditional) - Study\"\n\\tempo 50\n.\n:4 0.3 0.2 0.1 2.1 1.1 0.1 2.4 0.3 0.2 1.1 0.1 1.1\n:4 0.2 0.1 2.1 0.1 1.1 0.1 3.1 2.1 0.1 2.1 4.1 0.1\n",
    "15-travis-thumb.alphatex": "\\title \"Travis Thumb Alternating Bass\"\n\\tempo 76\n.\n:8 3.6 0.3 2.5 2.2 2.6 2.2 0.6 2.4 2.5 2.2 0.1 1.1\n:8 3.6 0.3 2.5 2.2 3.1 2.2 0.6 2.4 2.5 2.2 3.1 0.1\n",
}

def main():
    with open(os.path.join(DATA, "beginner_songs.json"), "w") as f:
        json.dump(SONGS, f, indent=1, ensure_ascii=False)
    print(f"beginner_songs.json: {len(SONGS)} songs")
    with open(os.path.join(DATA, "bundled_changelog.json"), "w") as f:
        json.dump(CHANGELOG, f, indent=1, ensure_ascii=False)
    print(f"bundled_changelog.json: {len(CHANGELOG)} releases")
    with open(os.path.join(DATA, "onboarding_questions.json"), "w") as f:
        json.dump(ONBOARDING, f, indent=1, ensure_ascii=False)
    print(f"onboarding_questions.json: {len(ONBOARDING['steps'])} steps")
    for name, text in ALPHATEX_SAMPLES.items():
        with open(os.path.join(SAMPLES, name), "w") as f:
            f.write(text)
    print(f"tab_samples: {len(ALPHATEX_SAMPLES)} alphaTex files")

if __name__ == "__main__":
    main()
