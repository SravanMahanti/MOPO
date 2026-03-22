type Locale = 'en' | 'te' | 'hi';

const translations: Record<Locale, Record<string, string>> = {
  en: {
    'nav.dashboard': 'Dashboard',
    'nav.ai_studio': 'AI Studio',
    'nav.piracy_protection': 'Piracy Protection',
    'nav.analytics': 'Analytics',
    'nav.campaigns': 'Campaigns',
    'nav.promotions': 'Promotions',
    'nav.billing': 'Billing',
    'b2c.discover': 'Discover',
    'b2c.watchlist': 'Watchlist',
    'b2c.favorites': 'Favorites',
    'b2c.community': 'Community',
    'b2c.ai_features': 'AI Features',
    'b2c.mood_journey': 'Mood Journey',
    'b2c.spoiler_shield': 'Spoiler Shield',
    'b2c.scene_vibes': 'Scene Vibes',
    'b2c.stats': 'Watch Stats',
    'b2c.lists': 'Curated Lists',
    'common.loading': 'Loading...',
    'common.error': 'Something went wrong',
    'common.no_movies': 'No movies available',
    'common.login_required': 'Please log in to continue',
    'common.search': 'Search',
    'common.save': 'Save',
    'common.cancel': 'Cancel',
    'common.submit': 'Submit',
  },
  te: {
    'nav.dashboard': 'డాష్‌బోర్డ్',
    'nav.ai_studio': 'AI స్టూడియో',
    'nav.piracy_protection': 'పైరసీ రక్షణ',
    'nav.analytics': 'విశ్లేషణలు',
    'nav.campaigns': 'ప్రచారాలు',
    'nav.promotions': 'ప్రమోషన్లు',
    'nav.billing': 'బిల్లింగ్',
    'b2c.discover': 'అన్వేషించు',
    'b2c.watchlist': 'చూడాల్సిన జాబితా',
    'b2c.favorites': 'ఇష్టమైనవి',
    'b2c.community': 'కమ్యూనిటీ',
    'b2c.ai_features': 'AI ఫీచర్లు',
    'b2c.mood_journey': 'మూడ్ జర్నీ',
    'b2c.spoiler_shield': 'స్పాయిలర్ షీల్డ్',
    'b2c.scene_vibes': 'సీన్ వైబ్స్',
    'b2c.stats': 'వాచ్ స్టాట్స్',
    'b2c.lists': 'క్యూరేటెడ్ జాబితాలు',
    'common.loading': 'లోడ్ అవుతోంది...',
    'common.error': 'ఏదో తప్పు జరిగింది',
    'common.no_movies': 'సినిమాలు అందుబాటులో లేవు',
    'common.login_required': 'కొనసాగించడానికి లాగిన్ అవ్వండి',
    'common.search': 'వెతకండి',
    'common.save': 'సేవ్',
    'common.cancel': 'రద్దు',
    'common.submit': 'సమర్పించు',
  },
  hi: {
    'nav.dashboard': 'डैशबोर्ड',
    'nav.ai_studio': 'AI स्टूडियो',
    'nav.piracy_protection': 'पायरेसी सुरक्षा',
    'nav.analytics': 'विश्लेषण',
    'nav.campaigns': 'अभियान',
    'nav.promotions': 'प्रमोशन',
    'nav.billing': 'बिलिंग',
    'b2c.discover': 'खोजें',
    'b2c.watchlist': 'देखने की सूची',
    'b2c.favorites': 'पसंदीदा',
    'b2c.community': 'समुदाय',
    'b2c.ai_features': 'AI फीचर्स',
    'b2c.mood_journey': 'मूड जर्नी',
    'b2c.spoiler_shield': 'स्पॉइलर शील्ड',
    'b2c.scene_vibes': 'सीन वाइब्स',
    'b2c.stats': 'वॉच स्टैट्स',
    'b2c.lists': 'क्यूरेटेड लिस्ट',
    'common.loading': 'लोड हो रहा है...',
    'common.error': 'कुछ गलत हो गया',
    'common.no_movies': 'कोई फिल्म उपलब्ध नहीं',
    'common.login_required': 'जारी रखने के लिए लॉगिन करें',
    'common.search': 'खोजें',
    'common.save': 'सेव करें',
    'common.cancel': 'रद्द करें',
    'common.submit': 'जमा करें',
  },
};

// Simple hook-compatible translation function
let currentLocale: Locale = 'en';

export function setLocale(locale: Locale) {
  currentLocale = locale;
  if (typeof window !== 'undefined') {
    localStorage.setItem('mopo-locale', locale);
  }
}

export function getLocale(): Locale {
  if (typeof window !== 'undefined') {
    return (localStorage.getItem('mopo-locale') as Locale) || 'en';
  }
  return 'en';
}

export function t(key: string): string {
  return translations[currentLocale]?.[key] ?? translations['en']?.[key] ?? key;
}

export function initLocale() {
  currentLocale = getLocale();
}

export type { Locale };
export { translations };
