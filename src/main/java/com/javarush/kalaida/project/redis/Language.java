package com.javarush.kalaida.project.redis;

import com.javarush.kalaida.project.domain.Continent;

import java.math.BigDecimal;
import java.util.Set;

public class Language {

   private String language;

   private Boolean isOfficial;

   private BigDecimal percentage;

    public String getLanguage() {
        return language;
    }

    public void setLanguage(String language) {
        this.language = language;
    }

    public Boolean getOfficial() {
        return isOfficial;
    }

    public void setOfficial(Boolean official) {
        isOfficial = official;
    }

    public BigDecimal getPercentage() {
        return percentage;
    }

    public void setPercentage(BigDecimal percentage) {
        this.percentage = percentage;
    }
}
