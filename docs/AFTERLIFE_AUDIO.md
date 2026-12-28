# Death aftermath audio and font

Ordinary deaths have no lobby music. The server records the displayed mood
at death. Only −100 activates the monochrome effect and the low-mood track
on the ash plain. Memories appear one at a time during free exploration.
Leaving the plain or disconnecting stops the track.

The existing low-mood track comes from the user-supplied `Numb (2).mp3`.
It plays at 0.72 speed with a lower pitch, filtering, mild bit crushing
and echo. The [audio manifest](../src/main/resources/assets/abjection/aftermath_audio_manifest.json)
records the filter and SHA-256 hashes of the source and bundled recording.
Minecraft's Music slider controls its volume.

The countdown uses [VCR OSD Mono](../src/main/resources/assets/abjection/font/aftermath_thin.json).
The mod also bundles Rajdhani Light by Indian Type Foundry with its
[SIL Open Font License 1.1](../src/main/resources/assets/abjection/font/rajdhani_ofl.txt).
