package com.mopo.dto.api;

/**
 * One quiz question as sent by a B2B user when creating a campaign or
 * adding questions to one (P2b). Accepts either four optionA–optionD
 * fields or a single {@code options} list of four strings.
 */
public class QuizQuestionForm {
    private String question;
    private String optionA;
    private String optionB;
    private String optionC;
    private String optionD;
    private Integer correctIndex;
    private Integer points;

    public String getQuestion() { return question; }
    public void setQuestion(String question) { this.question = question; }

    public String getOptionA() { return optionA; }
    public void setOptionA(String optionA) { this.optionA = optionA; }

    public String getOptionB() { return optionB; }
    public void setOptionB(String optionB) { this.optionB = optionB; }

    public String getOptionC() { return optionC; }
    public void setOptionC(String optionC) { this.optionC = optionC; }

    public String getOptionD() { return optionD; }
    public void setOptionD(String optionD) { this.optionD = optionD; }

    public Integer getCorrectIndex() { return correctIndex; }
    public void setCorrectIndex(Integer correctIndex) { this.correctIndex = correctIndex; }

    public Integer getPoints() { return points; }
    public void setPoints(Integer points) { this.points = points; }

    /** Accepts an options list as an alternative to optionA–optionD. */
    public void setOptions(java.util.List<String> options) {
        if (options != null && options.size() == 4) {
            this.optionA = options.get(0);
            this.optionB = options.get(1);
            this.optionC = options.get(2);
            this.optionD = options.get(3);
        }
    }
}
