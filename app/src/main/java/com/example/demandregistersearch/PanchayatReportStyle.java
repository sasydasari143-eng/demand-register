package com.example.demandregistersearch;

import android.webkit.WebView;

final class PanchayatReportStyle {
    static final int BLUE = 0xff174887;
    private static final String PORTAL_HEADINGS =
            "(() => {const css='h1,h2,h3,h4,h5,h6,[role=heading]{color:#174887!important}'"
            + "+' th,thead td,[role=columnheader],.card-header,.panel-heading{background:#174887!important;color:#fff!important}'"
            + "+' .card-header *,.panel-heading *{color:#fff!important}';"
            + "function apply(doc){if(!doc||!doc.head)return;"
            + "if(!doc.getElementById('demand-register-blue-headings')){const style=doc.createElement('style');"
            + "style.id='demand-register-blue-headings';style.textContent=css;doc.head.appendChild(style);}"
            + "doc.querySelectorAll('iframe,frame').forEach(frame=>{if(frame.contentDocument)apply(frame.contentDocument);"
            + "if(!frame.demandRegisterBlueHeadings){frame.demandRegisterBlueHeadings=true;"
            + "frame.addEventListener('load',()=>apply(frame.contentDocument));}});}"
            + "apply(document);})()";

    private PanchayatReportStyle() {}

    static void applyPortalHeadings(WebView view) {
        view.evaluateJavascript(PORTAL_HEADINGS, null);
    }
}
