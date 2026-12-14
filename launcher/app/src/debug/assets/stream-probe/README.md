# Streaming probe fixture

`StreamPlaybackProbeActivity` expects a local `fixture.mp4` here. The video is
generated test data and is not committed. Prepare it before building an APK for
the probe; ordinary debug builds do not require it, but the probe reports a
missing-asset error if launched without it.

The 30-minute measurements used the generated
`artifacts/video-fixtures/assets/stress_10min_240p.mp4` from
`dev/video-fixtures.sh`, repeated four times without re-encoding. On the test
workstation the existing coordinator media-tools image supplied FFmpeg:

```sh
docker run --rm --network none -v "$PWD:/workspace" --entrypoint ffmpeg \
  wf-coordinator-python-test:local-314-pyside6 \
  -hide_banner -loglevel error -nostdin -y -stream_loop 3 \
  -i /workspace/artifacts/video-fixtures/assets/stress_10min_240p.mp4 \
  -map 0 -c copy -movflags +faststart \
  /workspace/launcher/app/src/debug/assets/stream-probe/fixture.mp4
```

The image must be available locally and writable bind-mount ownership must match
the user's Docker configuration. The resulting fixture is about 54 MB, 40
minutes and 0.18 Mbit/s; its burned-in timecode repeats every ten minutes. It is
not representative of a high-bitrate film. Follow the project build and deployment
how-tos for compilation, checks and installation.
