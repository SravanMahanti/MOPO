'use client';

import { useState, useEffect } from 'react';
import { Info, X } from 'lucide-react';

interface FeatureGuideProps {
  featureId: string;
  title: string;
  description: string;
}

export function FeatureGuide({ featureId, title, description }: FeatureGuideProps) {
  const [isVisible, setIsVisible] = useState(false);

  useEffect(() => {
    // Check if user has dismissed this feature guide
    const dismissed = localStorage.getItem(`feature-guide-dismissed-${featureId}`);
    if (!dismissed) {
      setIsVisible(true);
    }
  }, [featureId]);

  const handleDismiss = () => {
    localStorage.setItem(`feature-guide-dismissed-${featureId}`, 'true');
    setIsVisible(false);
  };

  if (!isVisible) return null;

  return (
    <div className="mb-6 rounded-lg bg-blue-500/10 border border-blue-500/20 p-4 flex items-start gap-3">
      <Info className="h-5 w-5 text-blue-400 flex-shrink-0 mt-0.5" />
      <div className="flex-1">
        <h3 className="font-medium text-blue-300 mb-1">{title}</h3>
        <p className="text-sm text-blue-200/80">{description}</p>
      </div>
      <button
        onClick={handleDismiss}
        className="text-blue-400 hover:text-blue-300 transition-colors flex-shrink-0"
      >
        <X className="h-4 w-4" />
      </button>
    </div>
  );
}
