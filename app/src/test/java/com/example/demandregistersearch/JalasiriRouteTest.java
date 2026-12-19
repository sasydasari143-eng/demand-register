package com.example.demandregistersearch;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class JalasiriRouteTest {
    @Test
    public void allowsOfficialEpanchayatAndGpmHostsOverHttps() {
        assertTrue(JalasiriRoute.allowed("https://epanchayat.telangana.gov.in/cs"));
        assertTrue(JalasiriRoute.allowed("https://epanchayat.telangana.gov.in/deptLoginVerified"));
        assertTrue(JalasiriRoute.allowed("https://tgprepanchayat.telangana.gov.in/GPMWEBNEW/loginverify?id=abc"));
        assertTrue(JalasiriRoute.allowed("https://tgprepanchayat.telangana.gov.in:443/GPMWEBNEW/UI/GramPanchayat/SoakPitProgress.aspx"));
        assertTrue(JalasiriRoute.isGpmHost("https://tgprepanchayat.telangana.gov.in/GPMWEBNEW/UI/Home.aspx"));
        assertFalse(JalasiriRoute.isGpmHost("https://epanchayat.telangana.gov.in/cs"));
    }

    @Test
    public void rejectsInsecureOrExternalUrls() {
        assertFalse(JalasiriRoute.allowed(null));
        assertFalse(JalasiriRoute.allowed("http://epanchayat.telangana.gov.in/cs"));
        assertFalse(JalasiriRoute.allowed("https://example.com/cs"));
        assertFalse(JalasiriRoute.allowed("https://epanchayat.telangana.gov.in.evil.com/cs"));
        assertFalse(JalasiriRoute.allowed("https://user@epanchayat.telangana.gov.in/cs"));
        assertFalse(JalasiriRoute.allowed("https://epanchayat.telangana.gov.in:8443/cs"));
    }
}
