#!/usr/bin/env bash
# Pruebas JUnit de la lógica sin Android (kotlinc en el PATH; KOTLIN_STDLIB apunta a kotlin-stdlib.jar).
set -euo pipefail
cd "$(dirname "$0")"
P=../../app/src/main/java/com/pulsarrm/nativeplayer
T=../../app/src/test/java/com/pulsarrm/nativeplayer
OUT=$(mktemp -d)
grep "^enum class LyricSide" $P/LocalLyricsRepository.kt | sed '1i package com.pulsarrm.nativeplayer' > "$OUT/LyricSide.kt"
kotlinc stubs/*.kt junit-shim/*.kt "$OUT/LyricSide.kt" $P/{StereoExpander,PhoneSpeakerProcessor,NativeAudioProcessing,BeatSink,BeatDetector,LyricsModel,LyricsParser,LibraryLogic,ThemeVisuals,L10n,LateralGain,Listening,BackupArchive,MonoReducer,AudioFeatures,Rules,RetryMemory,VideoTiming,ArtistNames}.kt $T/*.kt -d "$OUT" 2>&1 | grep -v "^warning:" || true
CLASSES=$(cd $T && ls *Test.kt | sed 's/\.kt$//; s/^/com.pulsarrm.nativeplayer./')
java -cp "$OUT:$KOTLIN_STDLIB" RunTestsKt $CLASSES
