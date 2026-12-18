# One image for every part of the Part 1 watch-together probe (docs/plans/2026-12-18-watch-together-measurements.md):
# the test service under Cloudflare's local runtime (wrangler dev / workerd), headless Chrome driven by puppeteer-core,
# the simulated home routers (iproute2 tc, iptables), a local TURN/STUN server standing in for Cloudflare's relay
# (coturn), and tcpdump for the address census. Nothing is installed on the desktop.
# Build: docker build -t homeboard-watch-probe:part1 probes/watch   (probes/watch/run.sh builds it for you)
FROM node:22-bookworm-slim@sha256:bb1bfa8eeb0ecbb463fc52f1b689d147b73f53cc57ab6cf0d22eb27504e27070

LABEL org.wbniv.project="homeboard-tv" \
      org.wbniv.purpose="watch-together Part 1 probe: local Worker, headless Chrome, simulated homes, local TURN" \
      org.wbniv.source="homeboard-tv/probes/watch/Dockerfile"

ARG CHROME_VERSION=159.0.8154.112

RUN apt-get update \
 && apt-get install -y --no-install-recommends \
      ca-certificates fonts-liberation iproute2 iptables tcpdump procps unzip \
      coturn=4.6.1-1 \
 && rm -rf /var/lib/apt/lists/*

WORKDIR /opt/watch
COPY package.json package-lock.json ./
RUN npm ci --no-audit --no-fund
RUN apt-get update && npx --no-install @puppeteer/browsers install "chrome@${CHROME_VERSION}" --path /opt/chrome --install-deps \
 && ln -s "$(find /opt/chrome -name chrome -type f -perm -u+x | head -1)" /usr/local/bin/chrome \
 && chrome --version \
 && rm -rf /var/lib/apt/lists/*

ENV WRANGLER_SEND_METRICS=false \
    CHROME_PATH=/usr/local/bin/chrome

COPY service ./service
COPY page ./page
COPY driver ./driver
COPY net ./net
