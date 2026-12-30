#!/usr/bin/env bash
set -euo pipefail
umask 077

project=${1:?}
instance=${2:?}
image=${3:?}
db_host=${4:?}
frontend=${5:?}
api_domain=${6:?}
region=${7:?}
bucket=${8:?}
model=${9:?}
access_ttl=${10:?}
refresh_ttl=${11:?}
renew_days=${12:?}
port=${13:?}

if ! [[ "$project" =~ ^[a-z0-9-]+$ && "$instance" =~ ^[a-z][a-z0-9-]*$ && "$instance" != redis ]] ||
    ! [[ "$image" =~ ^[a-z0-9./_-]+:[a-f0-9]{40}$ ]] ||
    ! [[ "$frontend" =~ ^https://[a-zA-Z0-9.-]+(:[0-9]+)?/?$ && "$api_domain" =~ ^[a-zA-Z0-9.-]+$ ]] ||
    ! [[ "$db_host" =~ ^[a-zA-Z0-9.-]+$ && "$region" =~ ^[a-z0-9-]+$ && "$bucket" =~ ^[a-z0-9.-]+$ ]] ||
    ! [[ "$model" =~ ^[a-zA-Z0-9._-]+$ && "$port" =~ ^[1-9][0-9]{0,4}$ && "$port" -le 65535 ]] ||
    ! [[ "$access_ttl" =~ ^[1-9][0-9]*$ && "$refresh_ttl" =~ ^[1-9][0-9]*$ && "$renew_days" =~ ^[0-9]+$ ]]; then
    echo "배포 인자가 유효하지 않습니다." >&2
    exit 1
fi

# 카카오 네이티브 앱 키(사용자앱, 업체앱)는 앱 안에 들어가는 공개 값이라 비밀 값으로 다루지 않는다.
env_file=$(mktemp)
trap 'rm -f "$env_file"' EXIT
cat > "$env_file" <<ENV
SPRING_PROFILES_ACTIVE=dev
SERVER_PORT=$port
DEV_DB_URL=jdbc:mysql://$db_host:3306/isajjim
DEV_DB_USERNAME=isajjim-user
DEV_REDIS_HOST=127.0.0.1
DEV_REDIS_PORT=6379
GOOGLE_CLOUD_PROJECT=$project
INFRA_FIREBASE_USE_ADC=true
GEMINI_MODEL=$model
FRONTEND_URL=$frontend
AI_MODE=mock
DEV_SWAGGER_URL=https://$api_domain
DEV_BASE_URL=https://$api_domain
JWT_ACCESS_TOKEN_EXPIRATION_TIME=$access_ttl
JWT_REFRESH_TOKEN_EXPIRATION_TIME=$refresh_ttl
JWT_REFRESH_TOKEN_REISSUE_LIMIT_DAYS=$renew_days
AWS_REGION=$region
AWS_S3_BUCKET=$bucket
KAKAO_NATIVE_APP_KEYS=1a0f62adf1e054f3c2d447190948b668,6ecc3291c8ffa710a4f9a80e81c324fb
TOSS_SUCCESS_URL=${frontend%/}/partner/credits/charge/success
TOSS_FAIL_URL=${frontend%/}/partner/credits/charge/fail
ENV

# 누락, 빈 값 또는 여러 줄 값은 기존 인스턴스를 교체하기 전에 거부한다.
append_secret() {
    local value
    value=$(gcloud secrets versions access latest --secret="$2" --project="$project")
    if [[ -z "$value" || "$value" == *$'\n'* || "$value" == *$'\r'* ]]; then
        echo "비밀 값의 형식이 올바르지 않습니다 ($2)." >&2
        exit 1
    fi
    printf '%s=%s\n' "$1" "$value" >> "$env_file"
}

append_secret DEV_DB_PASSWORD db-password
append_secret GEMINI_API_KEY gemini-api-key
append_secret JWT_SECRET jwt-secret
append_secret APP_ENCRYPTION_KEY app-encryption-key
append_secret AUTH_TOKEN auth-token
append_secret KAKAO_CLIENT_ID kakao-client-id
append_secret KAKAO_CLIENT_SECRET kakao-client-secret
append_secret KAKAO_ADMIN_KEY kakao-admin-key
append_secret GOOGLE_CLIENT_ID google-client-id
append_secret GOOGLE_CLIENT_SECRET google-client-secret
append_secret NAVER_CLIENT_ID naver-client-id
append_secret NAVER_CLIENT_SECRET naver-client-secret
append_secret AWS_ACCESS_KEY aws-access-key
append_secret AWS_SECRET_KEY aws-secret-key
append_secret TOSS_CLIENT_KEY toss-client-key
append_secret TOSS_SECRET_KEY toss-secret-key

sudo docker pull "$image"
if sudo docker container inspect redis >/dev/null 2>&1; then
    sudo docker start redis >/dev/null
else
    sudo docker run -d --name redis --network host --restart unless-stopped \
        redis:7.4-alpine redis-server --bind 127.0.0.1 --protected-mode yes
fi

previous="$instance-previous"
if sudo docker container inspect "$previous" >/dev/null 2>&1; then
    echo "이전 배포의 복구용 컨테이너를 확인하세요." >&2
    exit 1
fi

has_previous=false
new_id=""
# EXIT 트랩이 호출한다.
# shellcheck disable=SC2329
rollback() {
    rm -f "$env_file"
    if [[ -n "$new_id" ]]; then
        sudo docker rm -f "$new_id" >/dev/null || true
    fi
    if [[ "$has_previous" == true ]]; then
        sudo docker rename "$previous" "$instance"
        sudo docker start "$instance" >/dev/null
    fi
}
trap 'rollback' EXIT

if sudo docker container inspect "$instance" >/dev/null 2>&1; then
    sudo docker rename "$instance" "$previous"
    has_previous=true
fi

# 생성 실패 시 기존 인스턴스를 중단하지 않고 이번 배포가 만든 ID만 제거한다.
new_id=$(sudo docker create --name "$instance" --network host --restart unless-stopped --env-file "$env_file" "$image")
if [[ -z "$new_id" ]]; then
    exit 1
fi
rm -f "$env_file"
if [[ "$has_previous" == true ]]; then
    sudo docker stop "$previous" >/dev/null
fi
sudo docker start "$new_id" >/dev/null
for ((attempt = 1; attempt <= 30; attempt++)); do
    code=$(curl --silent --connect-timeout 2 --max-time 5 --output /dev/null \
        --write-out '%{http_code}' "http://127.0.0.1:$port/api/health" || true)
    if [[ "$code" == 200 ]]; then
        trap - EXIT
        if [[ "$has_previous" == true ]]; then
            sudo docker rm "$previous" >/dev/null
        fi
        exit 0
    fi
    sleep 3
done
exit 1
