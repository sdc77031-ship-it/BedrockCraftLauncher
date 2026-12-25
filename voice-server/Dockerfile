FROM node:22-alpine

WORKDIR /app
COPY package.json ./
RUN npm install --omit=dev

COPY server.js ./
COPY lib ./lib

ENV NODE_ENV=production
ENV PORT=8787
ENV DATA_FILE=/data/store.json

VOLUME ["/data"]
EXPOSE 8787

CMD ["node", "server.js"]
