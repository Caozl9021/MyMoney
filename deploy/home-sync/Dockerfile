# Stage 1: 构建 Web 管理后台静态产物
FROM node:22-alpine AS web-builder
WORKDIR /src/web
COPY web/package.json web/package-lock.json ./
RUN npm ci
COPY web/ ./
RUN npm run build

# Stage 2: 编译单二进制 Rust 服务端（RustEmbed 会内嵌 ../web/dist）
FROM rust:1-bookworm AS server-builder
WORKDIR /src/server-rs
COPY server-rs/Cargo.toml server-rs/Cargo.lock server-rs/build.rs server-rs/schema.sql ./
COPY server-rs/src ./src
COPY --from=web-builder /src/web/dist /src/web/dist
RUN cargo build --release --locked

# Stage 3: 最小运行时镜像
FROM debian:bookworm-slim AS runtime
RUN apt-get update \
    && apt-get install -y --no-install-recommends ca-certificates curl \
    && rm -rf /var/lib/apt/lists/* \
    && useradd --system --create-home --home-dir /srv/mymoney-home --shell /usr/sbin/nologin mymoney \
    && mkdir -p /srv/mymoney-home/backups \
    && chown -R mymoney:mymoney /srv/mymoney-home

COPY --from=server-builder /src/server-rs/target/release/mymoney-home /usr/local/bin/mymoney-home

USER mymoney
WORKDIR /srv/mymoney-home

ENV MYMONEY_PORT=8080
ENV MYMONEY_BACKUP_DIR=/srv/mymoney-home/backups

EXPOSE 8080

CMD ["sh", "-c", "mymoney-home migrate && exec mymoney-home serve --host 0.0.0.0"]
