#!/usr/bin/env bash
set -euo pipefail

cd "${DOCKER_COMPOSE_DIR:-$(dirname "$0")/..}"
service_file=./configs/nginx/service-url.inc
current=""
if [[ -s "$service_file" ]]; then
    current=$(sed -nE 's/^set [$]service_url (spring-blue|spring-green);$/\1/p' "$service_file")
    if [[ "$current" != spring-blue && "$current" != spring-green ]]; then
        echo "현재 서비스 설정이 유효하지 않아 전환을 중단합니다." >&2
        exit 1
    fi
fi

target=spring-blue
port=8080
if [[ "$current" == spring-blue ]]; then
    target=spring-green
    port=8081
fi

docker compose config --quiet
# 앱 배포 중 양쪽 인스턴스가 공유하는 Redis를 교체하지 않는다.
docker compose up -d --no-recreate redis
docker compose up -d --no-deps --pull always "$target"

# 인증 오류나 부분 기동을 정상으로 취급하지 않는다.
ready=false
for ((attempt = 1; attempt <= 30; attempt++)); do
    code=$(curl --silent --connect-timeout 2 --max-time 5 --output /dev/null \
        --write-out '%{http_code}' "http://127.0.0.1:$port/api/health" || true)
    if [[ "$code" == 200 ]]; then
        ready=true
        break
    fi
    sleep 3
done
if [[ "$ready" != true ]]; then
    # 자동 재시작 설정 때문에 그대로 두면 계속 다시 켜진다.
    docker compose stop "$target"
    echo "$target 준비 실패. 기존 서비스를 유지합니다. 원인: docker logs $target" >&2
    exit 1
fi

select_service() {
    printf "set \$service_url %s;\n" "$1" > "$service_file"
}

select_service "$target"
if [[ -n "$current" ]]; then
    if ! docker exec nginx nginx -t || ! docker exec nginx nginx -s reload; then
        select_service "$current"
        echo "Nginx 설정을 복원했습니다." >&2
        exit 1
    fi
    docker compose stop "$current"
else
    docker compose up -d nginx certbot
    docker exec nginx nginx -t
fi
echo "$target 전환을 완료했습니다."
