/**
 * MOPO Theme Switcher
 * Handles theme switching, persistence, and UI for the MOPO platform
 */

(function() {
    'use strict';

    // Theme definitions
    const THEMES = [
        { id: 'dark-red', name: 'Dark Red', icon: 'fa-fire' },
        { id: 'dark-blue', name: 'Ocean Night', icon: 'fa-cloud-moon' },
        { id: 'dark-purple', name: 'Midnight Violet', icon: 'fa-moon' },
        { id: 'light', name: 'Light Mode', icon: 'fa-sun' },
        { id: 'ocean', name: 'Teal Waters', icon: 'fa-fish' }
    ];

    const STORAGE_KEY = 'mopo-theme';
    const DEFAULT_THEME = 'dark-red';

    /**
     * Get the current theme from localStorage or return default
     */
    function getCurrentTheme() {
        try {
            return localStorage.getItem(STORAGE_KEY) || DEFAULT_THEME;
        } catch (e) {
            return DEFAULT_THEME;
        }
    }

    /**
     * Save theme preference to localStorage
     */
    function saveTheme(themeId) {
        try {
            localStorage.setItem(STORAGE_KEY, themeId);
        } catch (e) {
            console.warn('Could not save theme preference:', e);
        }
    }

    /**
     * Apply a theme to the document
     */
    function applyTheme(themeId) {
        document.documentElement.setAttribute('data-theme', themeId);
        saveTheme(themeId);
        updateThemeToggleButton(themeId);
        updateActiveThemeOption(themeId);
    }

    /**
     * Update the toggle button text/icon
     */
    function updateThemeToggleButton(themeId) {
        const btn = document.getElementById('themeToggleBtn');
        if (!btn) return;

        const theme = THEMES.find(t => t.id === themeId) || THEMES[0];
        const icon = btn.querySelector('i');
        const text = btn.querySelector('span');

        if (icon) {
            icon.className = 'fas ' + theme.icon;
        }
        if (text) {
            text.textContent = theme.name;
        }
    }

    /**
     * Update the active state in the dropdown
     */
    function updateActiveThemeOption(themeId) {
        const options = document.querySelectorAll('.theme-option');
        options.forEach(option => {
            if (option.dataset.theme === themeId) {
                option.classList.add('active');
            } else {
                option.classList.remove('active');
            }
        });
    }

    /**
     * Toggle the theme dropdown visibility
     */
    function toggleDropdown() {
        const dropdown = document.getElementById('themeDropdown');
        if (dropdown) {
            dropdown.classList.toggle('show');
        }
    }

    /**
     * Close dropdown when clicking outside
     */
    function handleClickOutside(event) {
        const switcher = document.querySelector('.theme-switcher');
        const dropdown = document.getElementById('themeDropdown');
        
        if (switcher && dropdown && !switcher.contains(event.target)) {
            dropdown.classList.remove('show');
        }
    }

    /**
     * Create the theme switcher HTML
     */
    function createThemeSwitcherHTML() {
        const currentTheme = getCurrentTheme();
        const currentThemeData = THEMES.find(t => t.id === currentTheme) || THEMES[0];

        let optionsHTML = THEMES.map(theme => `
            <div class="theme-option ${theme.id === currentTheme ? 'active' : ''}" 
                 data-theme="${theme.id}" 
                 role="button" 
                 tabindex="0"
                 aria-label="Select ${theme.name} theme">
                <div class="theme-color-preview preview-${theme.id}"></div>
                <span class="theme-option-name">${theme.name}</span>
            </div>
        `).join('');

        return `
            <div class="theme-switcher">
                <button id="themeToggleBtn" 
                        class="theme-toggle-btn" 
                        aria-haspopup="true" 
                        aria-expanded="false"
                        aria-label="Change theme">
                    <i class="fas ${currentThemeData.icon}"></i>
                    <span>${currentThemeData.name}</span>
                    <i class="fas fa-chevron-down" style="font-size: 0.7rem; margin-left: 4px;"></i>
                </button>
                <div id="themeDropdown" class="theme-dropdown" role="menu">
                    <div style="padding: 8px 15px; border-bottom: 1px solid var(--mopo-border); margin-bottom: 8px;">
                        <small style="color: var(--mopo-muted); font-weight: 600; text-transform: uppercase; letter-spacing: 1px;">
                            Choose Theme
                        </small>
                    </div>
                    ${optionsHTML}
                </div>
            </div>
        `;
    }

    /**
     * Initialize theme switcher on a container
     */
    function initThemeSwitcher(container) {
        if (!container) return;

        // Insert the theme switcher HTML
        container.innerHTML = createThemeSwitcherHTML();

        // Add event listeners
        const toggleBtn = container.querySelector('#themeToggleBtn');
        const themeOptions = container.querySelectorAll('.theme-option');

        if (toggleBtn) {
            toggleBtn.addEventListener('click', function(e) {
                e.preventDefault();
                e.stopPropagation();
                toggleDropdown();
            });
        }

        themeOptions.forEach(option => {
            option.addEventListener('click', function(e) {
                e.preventDefault();
                e.stopPropagation();
                const themeId = this.dataset.theme;
                applyTheme(themeId);
                toggleDropdown();
            });

            // Keyboard accessibility
            option.addEventListener('keydown', function(e) {
                if (e.key === 'Enter' || e.key === ' ') {
                    e.preventDefault();
                    const themeId = this.dataset.theme;
                    applyTheme(themeId);
                    toggleDropdown();
                }
            });
        });
    }

    /**
     * Apply saved theme on page load (before DOM is ready to prevent flash)
     */
    function applyInitialTheme() {
        const savedTheme = getCurrentTheme();
        document.documentElement.setAttribute('data-theme', savedTheme);
    }

    /**
     * Initialize the theme system
     */
    function init() {
        // Find theme switcher containers and initialize them
        const containers = document.querySelectorAll('[data-theme-switcher]');
        containers.forEach(initThemeSwitcher);

        // Update button state after DOM is ready
        const currentTheme = getCurrentTheme();
        updateThemeToggleButton(currentTheme);
        updateActiveThemeOption(currentTheme);

        // Close dropdown when clicking outside
        document.addEventListener('click', handleClickOutside);

        // Close dropdown on Escape key
        document.addEventListener('keydown', function(e) {
            if (e.key === 'Escape') {
                const dropdown = document.getElementById('themeDropdown');
                if (dropdown) {
                    dropdown.classList.remove('show');
                }
            }
        });
    }

    // Apply initial theme immediately (before DOM ready)
    applyInitialTheme();

    // Initialize when DOM is ready
    if (document.readyState === 'loading') {
        document.addEventListener('DOMContentLoaded', init);
    } else {
        init();
    }

    // Expose public API
    window.MopoTheme = {
        apply: applyTheme,
        getCurrent: getCurrentTheme,
        getThemes: function() { return THEMES.slice(); }
    };
})();
