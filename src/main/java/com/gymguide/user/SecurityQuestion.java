package com.gymguide.user;

public enum SecurityQuestion {
    FIRST_PET("What was the name of your first pet?"),
    CHILDHOOD_STREET("What street did you live on as a child?"),
    FIRST_TEACHER("What was your first teacher's last name?"),
    FAVORITE_BOOK("What is the title of your favourite childhood book?"),
    BIRTH_CITY("In which city were your parents married?"),
    FIRST_CONCERT("What was the first concert you attended?"),
    DREAM_JOB("What did you want to be when you grew up?");

    public final String text;

    SecurityQuestion(String text) {
        this.text = text;
    }
}
