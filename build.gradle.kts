// AGP 9.5.3 brings these libraries onto the plugin classpath at versions with published security
// advisories. A constraint only sets a minimum, so a newer AGP that needs a higher version still
// wins. The versions match gradle/libs.versions.toml; keep the two in step.
buildscript {
    dependencies {
        constraints {
            classpath("org.bouncycastle:bcprov-jdk18on:1.85")
            classpath("org.bouncycastle:bcpkix-jdk18on:1.85")
            classpath("com.google.guava:guava:33.7.2-jre")
            classpath("org.apache.httpcomponents:httpclient:4.5.13")
            classpath("org.apache.commons:commons-lang3:3.18.0")
            classpath("org.bitbucket.b_c:jose4j:0.9.6")
            classpath("org.jdom:jdom2:2.0.6.1")
        }
    }
}

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.test) apply false
    alias(libs.plugins.baselineprofile) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
}
