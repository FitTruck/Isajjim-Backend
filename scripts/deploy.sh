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

# reload는 신호만 보내고 성공으로 끝나므로, 실행 중인 Nginx가 실제로 쓰는 서비스를 확인한다.
nginx_uses() {
    local attempt
    for ((attempt = 1; attempt <= 10; attempt++)); do
        [[ "$(docker exec nginx wget -q -T 2 -O - http://127.0.0.1:8090/ 2> /dev/null)" == "$1" ]] && return 0
        sleep 1
    done
    return 1
}

select_service() {
    printf "set \$service_url %s;\n" "$1" > "$service_file"
}

switch_to() {
    select_service "$1" && docker exec nginx nginx -t && docker exec nginx nginx -s reload && nginx_uses "$1"
}

if [[ -n "$current" ]]; then
    if ! switch_to "$target"; then
        # 늦게 적용된 새 설정이 있어도 $target을 끄기 전에 되돌린다.
        switch_to "$current" || true
        docker compose stop "$target"
        echo "Nginx가 새 설정을 적용하지 못해 $current를 유지합니다. 원인: docker logs nginx" >&2
        exit 1
    fi
    # 이전 Nginx 프로세스가 이미 받은 요청은 아직 $current로 간다.
    sleep 2
    docker compose stop "$current"
else
    select_service "$target"
    if ! docker compose up -d nginx certbot || ! nginx_uses "$target"; then
        docker compose stop "$target"
        echo "Nginx가 $target에 연결하지 못했습니다. 원인: docker logs nginx" >&2
        exit 1
    fi
fi
echo "$target 전환을 완료했습니다."
