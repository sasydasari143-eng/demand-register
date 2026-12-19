package com.example.demandregistersearch;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class EpanchayatNavHelperTest {
    @Test
    public void identifiesAllThreeSecondaryLoginModules() {
        assertTrue(EpanchayatNavHelper.requiresSecondaryLogin("House Tax New"));
        assertTrue(EpanchayatNavHelper.requiresSecondaryLogin("eGramSwaraj"));
        assertTrue(EpanchayatNavHelper.requiresSecondaryLogin("GP Monitoring New"));
        assertFalse(EpanchayatNavHelper.requiresSecondaryLogin("House Tax"));
        assertFalse(EpanchayatNavHelper.requiresSecondaryLogin("PRIS"));
        assertFalse(EpanchayatNavHelper.requiresSecondaryLogin("GP Monitoring"));
        assertFalse(EpanchayatNavHelper.requiresSecondaryLogin("EPMIS"));
        assertFalse(EpanchayatNavHelper.requiresSecondaryLogin("HRMS"));
        assertFalse(EpanchayatNavHelper.requiresSecondaryLogin("Support"));
    }

    @Test
    public void resolvesOnlyOfficialHttpsUrls() {
        assertEquals("https://epanchayat.telangana.gov.in/htax/HTAX/htaxcollStatus.do",
                EpanchayatNavHelper.resolveSafeUrl("https://epanchayat.telangana.gov.in/htax/menuForm.do", "HTAX/htaxcollStatus.do"));
        assertEquals("https://tgprepanchayat.telangana.gov.in/ePDept/UI/HouseTax/SearchAssessmentDetails.aspx",
                EpanchayatNavHelper.resolveSafeUrl("https://tgprepanchayat.telangana.gov.in/ePDept/UI/Home", "/ePDept/UI/HouseTax/SearchAssessmentDetails.aspx"));
        assertEquals("", EpanchayatNavHelper.resolveSafeUrl("https://epanchayat.telangana.gov.in/ihome", "javascript:void(0)"));
        assertEquals("", EpanchayatNavHelper.resolveSafeUrl("https://epanchayat.telangana.gov.in/ihome", "https://evil.example.com/phish"));
    }

    @Test
    public void matchesSearchCaseInsensitively() {
        assertTrue(EpanchayatNavHelper.matchesSearch("House Tax Assessments", ""));
        assertTrue(EpanchayatNavHelper.matchesSearch("House Tax Assessments", "assessment"));
        assertFalse(EpanchayatNavHelper.matchesSearch("House Tax Assessments", "auction"));
    }
}
