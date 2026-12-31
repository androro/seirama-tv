#!/usr/bin/env bash
# Host tests use public pinned dependencies and the compiled Android constants.
set -euo pipefail
cd "$(dirname "$0")/.."
mkdir -p .cache out/launcher-tests
dependency() {
  local file=".cache/provider-test-$1.jar"
  if [ ! -f "$file" ]; then
    curl -fsS "https://repo.maven.apache.org/maven2/$2/$1.jar" -o "$file"
  fi
  if command -v sha256sum >/dev/null; then echo "$3  $file" | sha256sum -c -
  else echo "$3  $file" | shasum -a 256 -c -; fi
}
dependency json-20240303 org/json/json/20240303 3cf6cd6892e32e2b4c1c39e0f52f5248a2f5b37646fdfbb79a66b46b618414ed
dependency icu4j-66.1 com/ibm/icu/icu4j/66.1 5dcca993f67fd6c357774f498d49b7e189b1d9a2cfce050cb4ee1dd96c800f1a
sources=(Labels AnimeMode AnimeLibrary Wallhaven SettingsNav AboutInfo Qr GalleryMode GalleryArtists AmbientBanner AmbientCache ArtistTransition ArtistSources ArtistMatch ArtistCatalog BrainzQueue ArtistIdentity ArtistEvidence ArtistBlend AmbientAlignment AmbientSource AmbientCommons LocationChoice Recovery Regions SettingsRules SetupFlow SetupImport OnvifHttp AlbumField AppGrid AppleArtwork ArtSource BackupRules Bmkg CameraBook CoverVideo Direction JapaneseReader Karaoke LatinReadings LyricApi LyricCache LyricFlow LyricLanguage LyricNames LyricProvider LyricSeek LyricTranslation MaterialPalette NeoLoad NeoPages NeoPalette NeoPerformance NeoTimes NothingFace SaverClock SaverCue SleeveFrame SmartCache Spring TerasClock ThemeDesign VisibleOrder WatchCardLayout WeatherModel WidgetText YouTubeLyrics)
tests=(LanguageTest SettingsNavTest AboutInfoTest GalleryModeTest GallerySearchTest AmbientBannerTest AmbientCacheTest ArtistTransitionTest ArtistSourcesTest ArtistMatchTest ArtistCatalogTest PhotoMissTest BrainzQueueTest ArtistIdentityTest ArtistEvidenceTest ArtistBlendTest AmbientAlignmentTest AmbientSourceTest LocationChoiceTest RecoveryTest RegionsTest SettingsRulesTest SetupTest CameraBookTest AlbumFieldTest AppGridTest AppleArtworkTest ArtSourceTest BackingTest BackupRulesTest BmkgTest CoverVideoTest DirectionTest KaraokeTest LatinReadingsTest LyricNamesTest LyricProviderTest LyricSeekTest LyricTranslationTest MaterialPaletteTest NeoPagesTest NeoPerformanceTest NeoPlusTest NeoRuntimeTest NothingFaceTest SaverClockTest SaverCueTest TerasClockTest ThemeDesignTest VisibleOrderTest WatchCardLayoutTest WeatherModelTest YouTubeLyricsTest)
files=(tests/ScriptReader.java)
for name in "${sources[@]}"; do files+=("app/src/app/seirama/tv/$name.java"); done
for name in "${tests[@]}"; do files+=("tests/$name.java"); done
sep=:
case "$(uname -s)" in MINGW*|CYGWIN*|MSYS*) sep=';' ;; esac
libs=".cache/provider-test-json-20240303.jar$sep.cache/provider-test-icu4j-66.1.jar"
javac -encoding UTF-8 -cp "$libs${sep}out/android/classes" -d out/launcher-tests "${files[@]}"
for name in "${tests[@]}"; do
  args=()
  if [ "$name" != LanguageTest ]; then args=("$name"); fi
  java -Dfile.encoding=UTF-8 -ea -cp "out/launcher-tests$sep$libs" app.seirama.tv.LanguageTest "${args[@]}"
done
