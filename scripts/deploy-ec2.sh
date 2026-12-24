#!/usr/bin/env bash
# EC2 서버에서 root로 실행하며, 내려받은 소스의 설정 파일과 새 이미지를 배포 폴더에 적용한다.
# 비밀 값은 배포 폴더의 .env, server.env, firebaseKey.json에만 있으며 바꾸거나 출력하지 않는다.
# 이 스크립트의 출력은 공개된 GitHub Actions 로그에 남는다.
set -euo pipefail

fail() {
    echo "$1" >&2
    exit 1
}

cd "$(dirname "$0")/.."
: "${DEPLOY_DIR:?}" "${IMAGE:?}" "${NGINX_HOST:?}"
NGINX_ALIASES=${NGINX_ALIASES:-}
[[ "$DEPLOY_DIR" == /* && -d "$DEPLOY_DIR" ]] || fail "배포 폴더가 없습니다: $DEPLOY_DIR"
[[ "$IMAGE" =~ ^[a-z0-9./_-]+@sha256:[a-f0-9]{64}$ ]] || fail "이미지 주소가 올바르지 않습니다."
[[ "$NGINX_HOST" =~ ^[a-zA-Z0-9.-]+$ ]] || fail "NGINX_HOST가 올바르지 않습니다."
[[ "$NGINX_ALIASES" =~ ^[a-zA-Z0-9.\ -]*$ ]] || fail "NGINX_ALIASES가 올바르지 않습니다."

env_file=$DEPLOY_DIR/.env
files=(docker-compose.yml scripts/deploy.sh configs/nginx/default.conf)
export HOME=/root # SSM은 HOME을 정해 주지 않는다.
export BACKEND_IMAGE=$IMAGE # .env에 적힌 값보다 우선한다.
export COMPOSE_PROGRESS=quiet # 진행 표시가 길면 SSM 출력 한도에 걸려 오류가 잘린다.

exec 9> /run/lock/isajjim-deploy.lock
flock -n 9 || fail "다른 배포가 진행 중입니다."
[[ -f "$env_file" ]] || fail "$env_file 파일이 없습니다."
nginx_status=$(docker inspect --format '{{.State.Status}}' nginx 2> /dev/null || true)
[[ "$nginx_status" == running ]] || fail "Nginx가 실행 중이 아닙니다. 인증서를 발급하고 Nginx를 먼저 켜세요."
# Compose 오류와 경고에는 .env 내용이 섞일 수 있어 출력하지 않는다. 경고만 있으면 성공으로 끝난다.
if ! compose_log=$(docker compose --file docker-compose.yml --project-directory "$DEPLOY_DIR" config --quiet 2>&1) ||
    [[ -n "$compose_log" ]]; then
    fail "Compose 설정에 오류나 경고가 있습니다. 서버에서 docker compose config --quiet로 .env와 server.env를 확인하세요. \$가 들어간 값은 작은따옴표로 감싸야 합니다."
fi

# 이미지를 받을 때마다 서버의 IAM 역할로 ECR에 로그인하므로 비밀번호를 저장하지 않는다.
if ! command -v docker-credential-ecr-login > /dev/null; then
    apt-get update -qq > /dev/null
    DEBIAN_FRONTEND=noninteractive apt-get install -y -qq amazon-ecr-credential-helper > /dev/null
fi
python3 - "$HOME/.docker/config.json" "${IMAGE%%/*}" << 'PY'
import json, os, sys

path, registry = sys.argv[1:]
config = {}
if os.path.exists(path):
    with open(path) as file:
        config = json.load(file)
helpers = config.setdefault("credHelpers", {})
if helpers.get(registry) != "ecr-login":
    helpers[registry] = "ecr-login"
    os.makedirs(os.path.dirname(path), mode=0o700, exist_ok=True)
    with open(path + ".next", "w", opener=lambda p, flags: os.open(p, flags, 0o600)) as file:
        json.dump(config, file, indent=2)
    os.replace(path + ".next", path)
PY

# 파일을 새로 만들지 않고 내용만 바꾼다. 소유자와 권한이 유지되고, Nginx에 마운트된 파일도 그대로 연결된다.
copy_files() {
    local file
    for file in "${files[@]}"; do
        cat "$1/$file" > "$2/$file"
    done
}

backup=$(mktemp -d)
mkdir -p "$backup/scripts" "$backup/configs/nginx"
finish() {
    local status=$?
    trap - EXIT
    if ((status != 0)); then
        copy_files "$backup" "$DEPLOY_DIR"
        # 새 설정을 이미 읽었을 수 있으므로 되돌린 설정을 다시 읽힌다.
        docker exec nginx nginx -s reload > /dev/null 2>&1 || true
        echo "배포에 실패해 이전 설정 파일로 되돌렸습니다." >&2
    fi
    rm -rf "$backup" "$env_file.next"
    # 컨테이너가 쓰지 않는 이전 백엔드 이미지만 지운다.
    docker image prune --all --force \
        --filter label=org.opencontainers.image.source=https://github.com/FitTruck/Isajjim-Backend > /dev/null ||
        echo "이전 이미지를 지우지 못했습니다." >&2
    exit "$status"
}
for file in "${files[@]}"; do
    cp "$DEPLOY_DIR/$file" "$backup/$file"
done
# 백업이 모두 끝난 뒤에만 되돌릴 수 있다.
trap finish EXIT

sed -i "s|NGINX_HOST|$NGINX_HOST|g; s|NGINX_ALIASES|$NGINX_ALIASES|g" configs/nginx/default.conf
copy_files . "$DEPLOY_DIR"
# 전환한 뒤에 실패할 일을 줄이려고 새 .env를 미리 만들어 둔다.
(umask 077 && awk -v image="$IMAGE" '!/^BACKEND_IMAGE=/ { print } END { print "BACKEND_IMAGE=" image }' \
    "$env_file" > "$env_file.next")
chown --reference="$env_file" "$env_file.next"
chmod --reference="$env_file" "$env_file.next"

bash "$DEPLOY_DIR/scripts/deploy.sh"
mv "$env_file.next" "$env_file"
echo "배포를 완료했습니다."
