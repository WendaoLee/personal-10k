FROM oven/bun:1-slim

WORKDIR /app

COPY package.json tsconfig.json ./
COPY src ./src
COPY public ./public
COPY bin ./bin
COPY rules ./rules
COPY samples ./samples
COPY ledger-demo ./ledger-demo

RUN mkdir -p /app/ledger /app/data /app/imports

ENV HOST=0.0.0.0
ENV PORT=4318
ENV P10K_REQUIRE_AUTH=1
ENV P10K_DATA_DIR=/app/data

EXPOSE 4318

CMD ["bun", "src/server.ts"]
