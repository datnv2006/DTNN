FROM ubuntu:22.04 AS builder

WORKDIR /app

# Cài đặt dependencies cần thiết
RUN apt-get update && \
    apt-get install -y curl && \
    curl -fsSL https://deb.nodesource.com/setup_22.x | bash - && \
    apt-get install -y nodejs && \
    npm install -g pnpm && \
    apt-get clean && \
    rm -rf /var/lib/apt/lists/*

# Copy package files trước để tận dụng Docker cache.
COPY package.json pnpm-lock.yaml* .npmrc .gitignore ./

# Install dependencies
RUN pnpm install --no-frozen-lockfile

# Copy source code (node_modules sẽ bị ignore nhờ .dockerignore)
COPY . .

# Build application
# Ensure build scripts are defined in package.json
RUN npm run lint
RUN npm run build:${BUILD_ENV:-prd}

# Production stage
FROM nginx:alpine

# Tạo user webuser không có quyền root
RUN addgroup -g 1001 -S webuser && \
    adduser -u 1001 -S webuser -G webuser

# Copy built files từ builder stage
COPY --from=builder --chown=webuser:webuser /app/dist/bundled/browser /usr/share/nginx/html

# Copy nginx configuration
COPY --chown=webuser:webuser ./nginx.conf /etc/nginx/nginx.conf


# Tạo thư mục cần thiết cho nginx và set permissions
RUN mkdir -p /var/cache/nginx /var/log/nginx && \
    chown -R webuser:webuser /var/cache/nginx /var/log/nginx /usr/share/nginx/html && \
    chmod -R 755 /var/cache/nginx /var/log/nginx


EXPOSE 80

CMD ["nginx", "-g", "daemon off;"]