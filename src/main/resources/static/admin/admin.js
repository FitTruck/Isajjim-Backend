'use strict';

const TOKEN_KEY = 'isajjim_admin_access_token';
const STATUS_LABEL = { PENDING: '대기', APPROVED: '승인', REJECTED: '거부' };
const ROLE_LABEL = { USER: '사용자', PARTNER: '파트너', ADMIN: '관리자' };
const USER_STATUS_LABEL = { PENDING: '이용약관 미동의', ACTIVE: '활성' };
const SOCIAL_LABEL = { KAKAO: '카카오', NAVER: '네이버', GOOGLE: '구글' };
const AI_STATUS_LABEL = { PENDING: '대기', PROCESSING: '분석중', COMPLETED: '완료', FAILED: '실패' };

const VIEWS = {
    applications: {
        endpoint: '/api/v1/admin/partner-applications',
        filterParamName: 'status',
        filterId: 'statusFilter',
        fixedValue: null,
        keywordFilterId: 'keywordFilter',
        sizeFilterId: 'sizeFilter',
        loadingId: 'loadingIndicator',
        tableBodyId: 'tableBody',
        pageInfoId: 'pageInfo',
        prevBtnId: 'prevBtn',
        nextBtnId: 'nextBtn',
        emptyMessage: '신청 내역이 없습니다.',
        colspan: 7,
        state: { page: 0, totalPages: 0, expandedId: null, lastList: [] }
    },
    companies: {
        endpoint: '/api/v1/admin/partner-applications',
        filterParamName: 'status',
        filterId: null,
        fixedValue: 'APPROVED',
        keywordFilterId: 'companyKeywordFilter',
        sizeFilterId: 'companySizeFilter',
        loadingId: 'companyLoadingIndicator',
        tableBodyId: 'companyTableBody',
        pageInfoId: 'companyPageInfo',
        prevBtnId: 'companyPrevBtn',
        nextBtnId: 'companyNextBtn',
        emptyMessage: '등록된 파트너가 없습니다.',
        colspan: 7,
        state: { page: 0, totalPages: 0, expandedId: null, lastList: [] }
    },
    users: {
        endpoint: '/api/v1/admin/users',
        filterParamName: 'role',
        filterId: 'roleFilter',
        fixedValue: null,
        keywordFilterId: 'userKeywordFilter',
        sizeFilterId: 'userSizeFilter',
        loadingId: 'userLoadingIndicator',
        tableBodyId: 'userTableBody',
        pageInfoId: 'userPageInfo',
        prevBtnId: 'userPrevBtn',
        nextBtnId: 'userNextBtn',
        emptyMessage: '등록된 유저가 없습니다.',
        colspan: 8,
        state: { page: 0, totalPages: 0, expandedId: null, lastList: [] }
    },
    estimates: {
        endpoint: '/api/v1/admin/estimates',
        filterParamName: 'aiStatus',
        filterId: 'estimateStatusFilter',
        fixedValue: null,
        keywordFilterId: 'estimateKeywordFilter',
        sizeFilterId: 'estimateSizeFilter',
        loadingId: 'estimateLoadingIndicator',
        tableBodyId: 'estimateTableBody',
        pageInfoId: 'estimatePageInfo',
        prevBtnId: 'estimatePrevBtn',
        nextBtnId: 'estimateNextBtn',
        emptyMessage: '견적서가 없습니다.',
        colspan: 6,
        state: { page: 0, totalPages: 0, expandedId: null, lastList: [], detailCache: {} }
    }
};
let currentView = 'applications';

function getToken() { return sessionStorage.getItem(TOKEN_KEY); }
function setToken(t) { sessionStorage.setItem(TOKEN_KEY, t); }
function clearToken() { sessionStorage.removeItem(TOKEN_KEY); }

function login(provider) {
    const redirectUri = window.location.origin + window.location.pathname;
    window.location.href = `/oauth2/authorization/${provider}?redirect_uri=${encodeURIComponent(redirectUri)}`;
    return false;
}

function logout() {
    apiFetch('/api/v1/auth/logout', { method: 'POST', keepalive: true }).catch(() => {});
    clearToken();
    window.location.replace(window.location.pathname);
}

function showLoginBanner(msg) {
    const el = document.getElementById('loginBanner');
    el.replaceChildren();
    if (!msg) return;
    const banner = document.createElement('div');
    banner.className = 'banner error';
    banner.textContent = msg;
    el.appendChild(banner);
}

function decodeJwtRole(token) {
    try {
        const payload = token.split('.')[1];
        const base64 = payload.replace(/-/g, '+').replace(/_/g, '/');
        const json = decodeURIComponent(
            atob(base64).split('').map(c => '%' + c.charCodeAt(0).toString(16).padStart(2, '0')).join('')
        );
        return JSON.parse(json).role;
    } catch (_) {
        return null;
    }
}

function render() {
    const token = getToken();
    document.getElementById('loginSection').classList.toggle('hidden', !!token);
    document.getElementById('accessDeniedSection').classList.add('hidden');
    document.getElementById('dashboardSection').classList.add('hidden');
    if (!token) return;

    const role = decodeJwtRole(token);
    if (role === null) {
        clearToken();
        render();
        showLoginBanner('유효하지 않은 토큰입니다. 다시 로그인해주세요.');
        return;
    }
    if (role !== 'ROLE_ADMIN') {
        document.getElementById('accessDeniedSection').classList.remove('hidden');
        return;
    }

    document.getElementById('dashboardSection').classList.remove('hidden');
    switchView(currentView);
}

function switchView(viewKey) {
    currentView = viewKey;
    document.getElementById('navApplications').classList.toggle('active', viewKey === 'applications');
    document.getElementById('navCompanies').classList.toggle('active', viewKey === 'companies');
    document.getElementById('navUsers').classList.toggle('active', viewKey === 'users');
    document.getElementById('navEstimates').classList.toggle('active', viewKey === 'estimates');
    document.getElementById('applicationsPanel').classList.toggle('hidden', viewKey !== 'applications');
    document.getElementById('companiesPanel').classList.toggle('hidden', viewKey !== 'companies');
    document.getElementById('usersPanel').classList.toggle('hidden', viewKey !== 'users');
    document.getElementById('estimatesPanel').classList.toggle('hidden', viewKey !== 'estimates');
    document.getElementById('forbiddenBanner').classList.add('hidden');
    document.getElementById('errorBanner').classList.add('hidden');
    loadView(viewKey);
}

async function apiFetch(path, options = {}) {
    const token = getToken();
    const res = await fetch(path, {
        ...options,
        headers: {
            'Authorization': 'Bearer ' + token,
            'Content-Type': 'application/json',
            ...(options.headers || {})
        }
    });
    let body = null;
    try { body = await res.json(); } catch (_) {}
    return { ok: res.ok, status: res.status, body };
}

function onFilterChange(viewKey) {
    VIEWS[viewKey].state.page = 0;
    loadView(viewKey);
}

const keywordDebounceTimers = {};

function onKeywordInput(viewKey) {
    clearTimeout(keywordDebounceTimers[viewKey]);
    keywordDebounceTimers[viewKey] = setTimeout(() => {
        VIEWS[viewKey].state.page = 0;
        loadView(viewKey);
    }, 400);
}

function setLoading(viewKey, isLoading) {
    const cfg = VIEWS[viewKey];
    document.getElementById(cfg.loadingId).classList.toggle('hidden', !isLoading);
    if (cfg.filterId) document.getElementById(cfg.filterId).disabled = isLoading;
    document.getElementById(cfg.sizeFilterId).disabled = isLoading;
}

async function loadView(viewKey) {
    const cfg = VIEWS[viewKey];
    setLoading(viewKey, true);
    try {
        const size = document.getElementById(cfg.sizeFilterId).value;
        const params = new URLSearchParams({ page: cfg.state.page, size, sort: 'createdDate,desc' });
        const filterValue = cfg.fixedValue || (cfg.filterId && document.getElementById(cfg.filterId).value);
        if (filterValue) params.set(cfg.filterParamName, filterValue);
        const keyword = cfg.keywordFilterId && document.getElementById(cfg.keywordFilterId).value.trim();
        if (keyword) params.set('keyword', keyword);

        const { ok, status: httpStatus, body } = await apiFetch(`${cfg.endpoint}?${params}`);

        if (httpStatus === 403) {
            document.getElementById('forbiddenBanner').classList.remove('hidden');
            document.getElementById('errorBanner').classList.add('hidden');
            document.getElementById(cfg.tableBodyId).innerHTML = '';
            document.getElementById(cfg.pageInfoId).textContent = '—';
            return;
        }
        if (httpStatus === 401) {
            clearToken();
            render();
            showLoginBanner('로그인이 만료되었습니다. 다시 로그인해주세요.');
            return;
        }
        if (!ok) {
            document.getElementById('errorBanner').textContent = `오류: ${body?.message || httpStatus}`;
            document.getElementById('errorBanner').classList.remove('hidden');
            return;
        }

        document.getElementById('forbiddenBanner').classList.add('hidden');
        document.getElementById('errorBanner').classList.add('hidden');

        const page = body.data;
        cfg.state.expandedId = null;
        if (cfg.state.detailCache) cfg.state.detailCache = {};
        cfg.state.lastList = page.content;
        cfg.state.totalPages = page.totalPages;
        renderTable(viewKey, page.content);
        document.getElementById(cfg.pageInfoId).textContent =
            `${page.totalElements}건 중 ${page.number + 1} / ${Math.max(page.totalPages, 1)} 페이지`;
        document.getElementById(cfg.prevBtnId).disabled = page.first;
        document.getElementById(cfg.nextBtnId).disabled = page.last;
    } finally {
        setLoading(viewKey, false);
    }
}

function changePage(viewKey, delta) {
    const cfg = VIEWS[viewKey];
    const next = cfg.state.page + delta;
    if (next < 0 || next >= cfg.state.totalPages) return;
    cfg.state.page = next;
    loadView(viewKey);
}

function renderTable(viewKey, list) {
    if (viewKey === 'users') {
        renderUserTable(list);
        return;
    }
    if (viewKey === 'estimates') {
        renderEstimateTable(list);
        return;
    }

    const cfg = VIEWS[viewKey];
    const tbody = document.getElementById(cfg.tableBodyId);
    tbody.innerHTML = '';
    if (!list.length) {
        tbody.innerHTML = `<tr class="empty-row"><td colspan="${cfg.colspan}">${cfg.emptyMessage}</td></tr>`;
        return;
    }
    list.forEach(p => {
        const row = document.createElement('tr');
        const actionsHtml = viewKey === 'companies'
            ? `
                <button class="btn-detail" data-action="detail" data-view="${viewKey}" data-id="${p.id}">상세</button>
                <button class="btn-delete" data-action="revokeCompany" data-id="${p.id}">파트너 권한 해제</button>
            `
            : `
                <button class="btn-detail" data-action="detail" data-view="${viewKey}" data-id="${p.id}">상세</button>
                <button class="btn-approve" ${p.approvalStatus === 'APPROVED' ? 'disabled' : ''} data-action="decide" data-id="${p.id}" data-status="APPROVED">승인</button>
                <button class="btn-reject" ${p.approvalStatus === 'REJECTED' ? 'disabled' : ''} data-action="decide" data-id="${p.id}" data-status="REJECTED">거부</button>
                <button class="btn-delete" data-action="removeApplication" data-id="${p.id}">삭제</button>
            `;
        row.innerHTML = `
            <td>${p.id}</td>
            <td>${escapeHtml(p.companyName)}</td>
            <td>${escapeHtml(p.representativeName)}</td>
            <td>${escapeHtml(p.businessRegistrationNumber)}</td>
            <td><span class="status-badge ${p.approvalStatus}">${STATUS_LABEL[p.approvalStatus] || p.approvalStatus}</span></td>
            <td>${formatDate(p.createdDate)}</td>
            <td class="actions">${actionsHtml}</td>
        `;
        tbody.appendChild(row);

        if (cfg.state.expandedId === p.id) {
            const detailRow = document.createElement('tr');
            detailRow.className = 'detail-row';
            detailRow.innerHTML = `
                <td colspan="${cfg.colspan}">
                    <div>연락처: ${escapeHtml(p.contactPhone || '-')}</div>
                    <div>사업장 주소: ${escapeHtml(p.businessAddress || '-')}</div>
                    <div>소개: ${escapeHtml(p.introduction || '-')}</div>
                    <div>사업자등록증: ${imageLink(p.businessRegistrationImageUrl)}</div>
                    ${p.approvalStatus === 'REJECTED' ? `<div>반려 사유: ${escapeHtml(p.rejectionReason || '-')}</div>` : ''}
                    <div>유저 ID: ${p.userId}</div>
                </td>
            `;
            tbody.appendChild(detailRow);
        }
    });
}

function renderUserTable(list) {
    const cfg = VIEWS.users;
    const tbody = document.getElementById(cfg.tableBodyId);
    tbody.innerHTML = '';
    if (!list.length) {
        tbody.innerHTML = `<tr class="empty-row"><td colspan="${cfg.colspan}">${cfg.emptyMessage}</td></tr>`;
        return;
    }
    list.forEach(u => {
        const row = document.createElement('tr');
        row.innerHTML = `
            <td>${u.id}</td>
            <td>${escapeHtml(u.name)}</td>
            <td>${escapeHtml(u.email)}</td>
            <td><span class="role-badge ${u.role}">${ROLE_LABEL[u.role] || u.role}</span></td>
            <td>${SOCIAL_LABEL[u.socialProvider] || u.socialProvider}</td>
            <td><span class="status-badge ${u.status}">${USER_STATUS_LABEL[u.status] || u.status}</span></td>
            <td>${formatDate(u.createdDate)}</td>
            <td class="actions">
                <button class="btn-detail" data-action="detail" data-view="users" data-id="${u.id}">상세</button>
            </td>
        `;
        tbody.appendChild(row);

        if (cfg.state.expandedId === u.id) {
            const detailRow = document.createElement('tr');
            detailRow.className = 'detail-row';
            detailRow.innerHTML = `
                <td colspan="${cfg.colspan}">
                    <div>프로필 이미지: ${imageLink(u.profileImageUrl)}</div>
                </td>
            `;
            tbody.appendChild(detailRow);
        }
    });
}

function renderEstimateTable(list) {
    const cfg = VIEWS.estimates;
    const tbody = document.getElementById(cfg.tableBodyId);
    tbody.innerHTML = '';
    if (!list.length) {
        tbody.innerHTML = `<tr class="empty-row"><td colspan="${cfg.colspan}">${cfg.emptyMessage}</td></tr>`;
        return;
    }
    list.forEach(e => {
        const row = document.createElement('tr');
        row.innerHTML = `
            <td>${e.estimateId}</td>
            <td>${escapeHtml(e.userName)} (${escapeHtml(e.userEmail)})</td>
            <td><span class="status-badge ${e.aiStatus}">${AI_STATUS_LABEL[e.aiStatus] || e.aiStatus}</span></td>
            <td>${e.preferredMovingDate || '-'}</td>
            <td>${formatDate(e.createdDate)}</td>
            <td class="actions">
                <button class="btn-detail" data-action="toggleEstimateDetail" data-id="${e.estimateId}">상세</button>
            </td>
        `;
        tbody.appendChild(row);

        if (cfg.state.expandedId === e.estimateId) {
            const detail = cfg.state.detailCache[e.estimateId];
            const detailRow = document.createElement('tr');
            detailRow.className = 'detail-row';
            detailRow.innerHTML = `<td colspan="${cfg.colspan}">${renderEstimateDetailContent(detail)}</td>`;
            tbody.appendChild(detailRow);
        }
    });
}

function renderEstimateDetailContent(detail) {
    if (!detail) return '불러오는 중...';
    if (detail.error) return `<span style="color:#dc2626;">${escapeHtml(detail.error)}</span>`;

    const formatLocation = (loc) => loc ? `${escapeHtml(loc.address)} ${escapeHtml(loc.detailAddress || '')}` : '-';
    const itemsHtml = (detail.items || []).length
        ? detail.items.map(item => `${item.category} / ${item.itemType} × ${item.quantity}`).join(', ')
        : '-';
    const imagesHtml = (detail.images || []).length
        ? detail.images.map(img => imageLink(img.imageUrl, `이미지 ${img.imageId}`)).join(', ')
        : '-';

    return `
        <div>출발지: ${formatLocation(detail.startLocation)}</div>
        <div>도착지: ${formatLocation(detail.endLocation)}</div>
        <div>견적 항목: ${itemsHtml}</div>
        <div>이미지: ${imagesHtml}</div>
    `;
}

async function toggleEstimateDetail(id) {
    const cfg = VIEWS.estimates;
    if (cfg.state.expandedId === id) {
        cfg.state.expandedId = null;
        renderTable('estimates', cfg.state.lastList);
        return;
    }

    cfg.state.expandedId = id;
    renderTable('estimates', cfg.state.lastList);

    if (!cfg.state.detailCache[id]) {
        const { ok, body } = await apiFetch(`/api/v1/admin/estimates/${id}`);
        cfg.state.detailCache[id] = ok ? body.data : { error: `조회 실패: ${body?.message || ''}` };
        if (cfg.state.expandedId === id) {
            renderTable('estimates', cfg.state.lastList);
        }
    }
}

function toggleDetail(viewKey, id) {
    const cfg = VIEWS[viewKey];
    cfg.state.expandedId = cfg.state.expandedId === id ? null : id;
    renderTable(viewKey, cfg.state.lastList);
}

async function decide(id, approvalStatus) {
    const requestBody = { approvalStatus };

    if (approvalStatus === 'REJECTED') {
        const rejectionReason = prompt('반려 사유를 입력하세요.');
        if (rejectionReason === null) return;
        if (!rejectionReason.trim()) { alert('반려 사유를 입력해야 합니다.'); return; }
        requestBody.rejectionReason = rejectionReason.trim();
    } else if (!confirm('이 신청을 승인하시겠습니까?')) {
        return;
    }

    const { ok, status, body } = await apiFetch(`/api/v1/admin/partner-applications/${id}`, {
        method: 'PATCH',
        body: JSON.stringify(requestBody)
    });
    if (status === 403) { document.getElementById('forbiddenBanner').classList.remove('hidden'); return; }
    if (!ok) { alert(`처리 실패: ${body?.message || status}`); return; }
    loadView('applications');
}

async function removeApplication(id) {
    if (!confirm('이 신청을 삭제하시겠습니까? 되돌릴 수 없습니다.')) return;
    const { ok, status, body } = await apiFetch(`/api/v1/admin/partner-applications/${id}`, { method: 'DELETE' });
    if (status === 403) { document.getElementById('forbiddenBanner').classList.remove('hidden'); return; }
    if (!ok) { alert(`삭제 실패: ${body?.message || status}`); return; }
    loadView('applications');
}

async function revokeCompany(id) {
    if (!confirm('이 파트너의 권한을 해제하시겠습니까? 해당 유저는 일반 사용자로 전환되고, 신청 내역이 삭제됩니다.')) return;
    const { ok, status, body } = await apiFetch(`/api/v1/admin/partner-applications/${id}`, { method: 'DELETE' });
    if (status === 403) { document.getElementById('forbiddenBanner').classList.remove('hidden'); return; }
    if (!ok) { alert(`처리 실패: ${body?.message || status}`); return; }
    loadView('companies');
}

function formatDate(iso) {
    if (!iso) return '-';
    return iso.replace('T', ' ').slice(0, 16);
}

function escapeHtml(str) {
    if (str == null) return '';
    return String(str)
        .replaceAll('&', '&amp;')
        .replaceAll('<', '&lt;')
        .replaceAll('>', '&gt;')
        .replaceAll('"', '&quot;')
        .replaceAll("'", '&#39;');
}

function imageLink(value, label) {
    if (!value) return '-';
    try {
        const url = new URL(value);
        if (url.protocol !== 'https:' || url.username || url.password) return '-';
        const link = document.createElement('a');
        link.href = url.href;
        link.target = '_blank';
        link.rel = 'noopener noreferrer';
        link.textContent = label || url.href;
        return link.outerHTML;
    } catch {
        return '-';
    }
}

document.addEventListener('input', event => {
    const view = event.target.dataset.keyword;
    if (view) onKeywordInput(view);
});

document.addEventListener('change', event => {
    const view = event.target.dataset.filter;
    if (view) onFilterChange(view);
});

document.addEventListener('click', event => {
    const control = event.target.closest('[data-action]');
    if (!control) return;
    event.preventDefault();
    const { action, provider, view, delta, status } = control.dataset;
    const id = Number(control.dataset.id);
    if (control.dataset.id && (!Number.isSafeInteger(id) || id <= 0)) return;
    switch (action) {
        case 'login': return login(provider);
        case 'logout': return logout();
        case 'view': return switchView(view);
        case 'page': return changePage(view, Number(delta));
        case 'detail': return toggleDetail(view, id);
        case 'toggleEstimateDetail': return toggleEstimateDetail(id);
        case 'decide': return decide(id, status);
        case 'removeApplication': return removeApplication(id);
        case 'revokeCompany': return revokeCompany(id);
    }
});

function init() {
    localStorage.removeItem(TOKEN_KEY);
    const params = new URLSearchParams(window.location.hash.slice(1));
    if (window.location.hash || window.location.search) {
        history.replaceState({}, '', window.location.pathname);
    }
    const accessToken = params.get('accessToken');
    const error = params.get('error');

    if (accessToken) {
        setToken(accessToken);
    } else if (error) {
        showLoginBanner(`로그인 실패: ${error}`);
    }

    render();
}

init();
