# ONCE motion

Remotion films for ONCE. `OnceChannel` is channel 000: a calm 60 s loop (1280x720, 30 fps, ~3.5 MB).

    cd motion && npm install
    npx remotion render src/index.ts OnceChannel out/once-channel.mp4 --codec h264 --crf 28
    cp out/once-channel.mp4 ../website/channel/once-000.mp4

The website deploy publishes it at https://once.kousozo.tech/channel/once-000.mp4, which ONCE Live plays as 000.
