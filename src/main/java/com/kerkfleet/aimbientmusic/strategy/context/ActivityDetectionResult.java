package com.kerkfleet.aimbientmusic.strategy.context;

/**
 * Result of activity detection analysis.
 * 
 * Contains the detected activity, confidence level, and supporting evidence
 * for the detection decision. This allows the music system to make informed
 * decisions about appropriate music based on player activity.
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public class ActivityDetectionResult {

    private final String activity;
    private final double confidence;
    private final String[] supportingEvidence;
    private final String[] conflictingEvidence;

    /**
     * Creates a new activity detection result.
     * 
     * @param activity            the detected activity name
     * @param confidence          confidence level (0.0 to 1.0)
     * @param supportingEvidence  evidence that supports this activity
     * @param conflictingEvidence evidence that conflicts with this activity
     */
    public ActivityDetectionResult(String activity, double confidence,
            String[] supportingEvidence, String[] conflictingEvidence) {
        this.activity = activity;
        this.confidence = Math.max(0.0, Math.min(1.0, confidence)); // Clamp to valid range
        this.supportingEvidence = supportingEvidence != null ? supportingEvidence.clone() : new String[0];
        this.conflictingEvidence = conflictingEvidence != null ? conflictingEvidence.clone() : new String[0];
    }

    /**
     * Creates a simple activity detection result with no evidence.
     * 
     * @param activity   the detected activity name
     * @param confidence confidence level (0.0 to 1.0)
     */
    public ActivityDetectionResult(String activity, double confidence) {
        this(activity, confidence, new String[0], new String[0]);
    }

    /**
     * Gets the detected activity name.
     * 
     * @return activity name
     */
    public String getActivity() {
        return activity;
    }

    /**
     * Gets the confidence level for this detection.
     * 
     * @return confidence level (0.0 to 1.0)
     */
    public double getConfidence() {
        return confidence;
    }

    /**
     * Gets evidence that supports this activity detection.
     * 
     * @return array of supporting evidence descriptions
     */
    public String[] getSupportingEvidence() {
        return supportingEvidence.clone();
    }

    /**
     * Gets evidence that conflicts with this activity detection.
     * 
     * @return array of conflicting evidence descriptions
     */
    public String[] getConflictingEvidence() {
        return conflictingEvidence.clone();
    }

    /**
     * Checks if this detection has high confidence.
     * 
     * @return true if confidence >= 0.8
     */
    public boolean isHighConfidence() {
        return confidence >= 0.8;
    }

    /**
     * Checks if this detection has medium confidence.
     * 
     * @return true if confidence >= 0.5 and < 0.8
     */
    public boolean isMediumConfidence() {
        return confidence >= 0.5 && confidence < 0.8;
    }

    /**
     * Checks if this detection has low confidence.
     * 
     * @return true if confidence < 0.5
     */
    public boolean isLowConfidence() {
        return confidence < 0.5;
    }

    /**
     * Gets a human-readable description of this detection result.
     * 
     * @return formatted description
     */
    public String getDescription() {
        StringBuilder desc = new StringBuilder();
        desc.append("Activity: ").append(activity)
                .append(" (confidence: ").append(String.format("%.1f%%", confidence * 100)).append(")");

        if (supportingEvidence.length > 0) {
            desc.append("\nSupporting: ").append(String.join(", ", supportingEvidence));
        }

        if (conflictingEvidence.length > 0) {
            desc.append("\nConflicting: ").append(String.join(", ", conflictingEvidence));
        }

        return desc.toString();
    }

    @Override
    public String toString() {
        return String.format("ActivityDetectionResult{activity='%s', confidence=%.2f}",
                activity, confidence);
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (obj == null || getClass() != obj.getClass()) {
            return false;
        }

        ActivityDetectionResult that = (ActivityDetectionResult) obj;
        return Double.compare(that.confidence, confidence) == 0 &&
                activity.equals(that.activity);
    }

    @Override
    public int hashCode() {
        return activity.hashCode() + Double.hashCode(confidence);
    }
}
