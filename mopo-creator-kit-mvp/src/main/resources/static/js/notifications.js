(function() {
    'use strict';

    var csrfToken, csrfHeader;
    var bellContainer;
    var dropdownVisible = false;
    var pollInterval = null;

    function init() {
        var csrfMeta = document.querySelector('meta[name="_csrf"]');
        var csrfHeaderMeta = document.querySelector('meta[name="_csrf_header"]');
        if (csrfMeta) csrfToken = csrfMeta.content;
        if (csrfHeaderMeta) csrfHeader = csrfHeaderMeta.content;

        injectBell();
        fetchUnreadCount();
        pollInterval = setInterval(fetchUnreadCount, 30000);

        document.addEventListener('click', function(e) {
            if (bellContainer && !bellContainer.contains(e.target)) {
                hideDropdown();
            }
        });
    }

    function injectBell() {
        var themeSwitcher = document.querySelector('.mopo-navbar [data-theme-switcher]');
        if (!themeSwitcher) return;

        var wrapper = themeSwitcher.closest('.d-flex') || themeSwitcher.parentElement;

        bellContainer = document.createElement('div');
        bellContainer.className = 'notification-bell-container';
        bellContainer.style.cssText = 'position:relative;margin-right:12px;';

        bellContainer.innerHTML =
            '<button class="notif-bell-btn" title="Notifications">' +
                '<i class="fas fa-bell"></i>' +
                '<span class="notif-badge d-none" id="notif-badge">0</span>' +
            '</button>' +
            '<div class="notif-dropdown d-none" id="notif-dropdown">' +
                '<div class="notif-dropdown-header">' +
                    '<span class="notif-dropdown-title">Notifications</span>' +
                    '<button class="notif-mark-all" id="notif-mark-all" title="Mark all as read">' +
                        '<i class="fas fa-check-double"></i> Mark all read' +
                    '</button>' +
                '</div>' +
                '<div class="notif-dropdown-body" id="notif-dropdown-body">' +
                    '<div class="notif-loading"><div class="spinner-border spinner-border-sm text-primary"></div></div>' +
                '</div>' +
                '<a href="/b2c/notifications" class="notif-dropdown-footer">View All Notifications</a>' +
            '</div>';

        wrapper.parentElement.insertBefore(bellContainer, wrapper);

        bellContainer.querySelector('.notif-bell-btn').addEventListener('click', function(e) {
            e.stopPropagation();
            if (dropdownVisible) {
                hideDropdown();
            } else {
                showDropdown();
            }
        });

        bellContainer.querySelector('#notif-mark-all').addEventListener('click', function(e) {
            e.stopPropagation();
            markAllRead();
        });

        injectStyles();
    }

    function fetchUnreadCount() {
        fetch('/b2c/api/notifications/count')
            .then(function(r) { return r.json(); })
            .then(function(data) {
                updateBadge(data.unreadCount || 0);
            })
            .catch(function() {});
    }

    function updateBadge(count) {
        var badge = document.getElementById('notif-badge');
        if (!badge) return;
        if (count > 0) {
            badge.textContent = count > 99 ? '99+' : count;
            badge.classList.remove('d-none');
        } else {
            badge.classList.add('d-none');
        }
    }

    function showDropdown() {
        var dd = document.getElementById('notif-dropdown');
        if (!dd) return;
        dd.classList.remove('d-none');
        dropdownVisible = true;
        loadDropdownNotifications();
    }

    function hideDropdown() {
        var dd = document.getElementById('notif-dropdown');
        if (!dd) return;
        dd.classList.add('d-none');
        dropdownVisible = false;
    }

    function loadDropdownNotifications() {
        var body = document.getElementById('notif-dropdown-body');
        body.innerHTML = '<div class="notif-loading"><div class="spinner-border spinner-border-sm text-primary"></div></div>';

        fetch('/b2c/api/notifications')
            .then(function(r) { return r.json(); })
            .then(function(data) {
                if (!data.notifications || data.notifications.length === 0) {
                    body.innerHTML = '<div class="notif-empty"><i class="fas fa-bell-slash"></i><p>No notifications yet</p></div>';
                    return;
                }
                var html = data.notifications.slice(0, 10).map(function(n) {
                    return renderNotificationItem(n);
                }).join('');
                body.innerHTML = html;

                body.querySelectorAll('.notif-item').forEach(function(item) {
                    item.addEventListener('click', function() {
                        var id = item.dataset.id;
                        var link = item.dataset.link;
                        if (id && !item.classList.contains('read')) {
                            markAsRead(id);
                        }
                        if (link) {
                            window.location.href = link;
                        }
                    });
                });
            })
            .catch(function() {
                body.innerHTML = '<div class="notif-empty"><p>Failed to load</p></div>';
            });
    }

    function renderNotificationItem(n) {
        var readClass = n.isRead ? 'read' : 'unread';
        return '<div class="notif-item ' + readClass + '" data-id="' + n.id + '" data-link="' + esc(n.link || '') + '">' +
            '<div class="notif-item-icon"><i class="' + esc(n.icon || 'fas fa-bell') + '"></i></div>' +
            '<div class="notif-item-content">' +
                '<div class="notif-item-title">' + esc(n.title) + '</div>' +
                '<div class="notif-item-time">' + esc(n.timeAgo) + '</div>' +
            '</div>' +
            (!n.isRead ? '<div class="notif-item-dot"></div>' : '') +
        '</div>';
    }

    function markAsRead(notificationId) {
        var headers = { 'Content-Type': 'application/json' };
        if (csrfHeader && csrfToken) headers[csrfHeader] = csrfToken;

        fetch('/b2c/api/notifications/' + notificationId + '/read', {
            method: 'POST',
            headers: headers
        }).then(function() {
            fetchUnreadCount();
        });
    }

    function markAllRead() {
        var headers = {};
        if (csrfHeader && csrfToken) headers[csrfHeader] = csrfToken;

        fetch('/b2c/api/notifications/read-all', {
            method: 'POST',
            headers: headers
        }).then(function() {
            fetchUnreadCount();
            document.querySelectorAll('.notif-item.unread').forEach(function(item) {
                item.classList.remove('unread');
                item.classList.add('read');
                var dot = item.querySelector('.notif-item-dot');
                if (dot) dot.remove();
            });
        });
    }

    var escDiv = document.createElement('div');
    function esc(text) {
        if (!text) return '';
        escDiv.textContent = text;
        return escDiv.innerHTML;
    }

    function injectStyles() {
        var style = document.createElement('style');
        style.textContent =
            '.notif-bell-btn{background:rgba(255,255,255,0.1);border:none;color:#fff;width:40px;height:40px;border-radius:50%;' +
            'display:flex;align-items:center;justify-content:center;font-size:1.1rem;cursor:pointer;position:relative;transition:all 0.2s;}' +
            '.notif-bell-btn:hover{background:rgba(255,255,255,0.2);transform:scale(1.05);}' +
            '.notif-badge{position:absolute;top:-2px;right:-2px;background:#e53935;color:#fff;font-size:0.65rem;font-weight:700;' +
            'min-width:18px;height:18px;border-radius:9px;display:flex;align-items:center;justify-content:center;padding:0 4px;' +
            'border:2px solid var(--mopo-bg,#0f0f1a);}' +
            '.notif-dropdown{position:absolute;top:calc(100% + 8px);right:0;width:360px;max-height:480px;' +
            'background:#1a1a2e;border:1px solid rgba(255,255,255,0.12);border-radius:14px;box-shadow:0 16px 48px rgba(0,0,0,0.5);' +
            'z-index:1100;display:flex;flex-direction:column;overflow:hidden;}' +
            '.notif-dropdown-header{display:flex;justify-content:space-between;align-items:center;padding:14px 16px;' +
            'border-bottom:1px solid rgba(255,255,255,0.08);}' +
            '.notif-dropdown-title{color:#fff;font-weight:700;font-size:1rem;}' +
            '.notif-mark-all{background:none;border:none;color:rgba(255,255,255,0.5);font-size:0.78rem;cursor:pointer;padding:4px 8px;border-radius:6px;}' +
            '.notif-mark-all:hover{color:#fff;background:rgba(255,255,255,0.08);}' +
            '.notif-dropdown-body{overflow-y:auto;max-height:340px;flex:1;}' +
            '.notif-dropdown-footer{display:block;text-align:center;padding:12px;color:var(--mopo-primary,#c62828);font-size:0.85rem;' +
            'font-weight:600;text-decoration:none;border-top:1px solid rgba(255,255,255,0.08);}' +
            '.notif-dropdown-footer:hover{background:rgba(255,255,255,0.04);color:#fff;}' +
            '.notif-item{display:flex;align-items:flex-start;gap:12px;padding:12px 16px;cursor:pointer;transition:background 0.15s;border-bottom:1px solid rgba(255,255,255,0.04);}' +
            '.notif-item:last-child{border-bottom:none;}' +
            '.notif-item:hover{background:rgba(255,255,255,0.05);}' +
            '.notif-item.unread{background:rgba(198,40,40,0.06);}' +
            '.notif-item-icon{width:36px;height:36px;border-radius:50%;background:rgba(255,255,255,0.08);display:flex;align-items:center;' +
            'justify-content:center;font-size:0.85rem;flex-shrink:0;}' +
            '.notif-item-content{flex:1;min-width:0;}' +
            '.notif-item-title{color:#fff;font-size:0.85rem;font-weight:500;line-height:1.3;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;}' +
            '.notif-item.unread .notif-item-title{font-weight:600;}' +
            '.notif-item-time{color:rgba(255,255,255,0.4);font-size:0.75rem;margin-top:2px;}' +
            '.notif-item-dot{width:8px;height:8px;border-radius:50%;background:#e53935;flex-shrink:0;margin-top:6px;}' +
            '.notif-loading{text-align:center;padding:30px;}' +
            '.notif-empty{text-align:center;padding:30px;color:rgba(255,255,255,0.4);}' +
            '.notif-empty i{font-size:2rem;display:block;margin-bottom:10px;opacity:0.3;}' +
            '@media(max-width:576px){.notif-dropdown{width:calc(100vw - 20px);right:-60px;}}';
        document.head.appendChild(style);
    }

    if (document.readyState === 'loading') {
        document.addEventListener('DOMContentLoaded', init);
    } else {
        init();
    }
})();
