package com.teknosin.ermmobile

import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.graphics.Color
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.content.Context
import android.view.KeyEvent

class MainActivity : Activity() {
    private lateinit var webView: WebView
    private lateinit var progress: ProgressBar
    private lateinit var errorView: TextView
    private val ermUrl = "https://erm.teknosin.com.tr/smartClick/Logon.faces"
    private val credentialStore by lazy { SecureCredentialStore(this) }
    private lateinit var updater: AppUpdater
    private lateinit var updateButton: TextView

    inner class LoginBridge {
        @JavascriptInterface fun getSavedUsername(): String = credentialStore.get("username")
        @JavascriptInterface fun getSavedPassword(): String = credentialStore.get("password")
        @JavascriptInterface fun saveLogin(username: String, password: String) {
            if (username.isNotBlank() && password.isNotBlank()) {
                credentialStore.put("username", username)
                credentialStore.put("password", password)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(17, 34, 58)
        window.navigationBarColor = Color.BLACK

        val root = FrameLayout(this)
        updater = AppUpdater(this, packageManager.getPackageInfo(packageName, 0).versionCode)
        webView = WebView(this)
        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            isIndeterminate = false
        }
        errorView = TextView(this).apply {
            text = "Bağlantı kurulamadı. İnternet bağlantınızı kontrol edip yeniden deneyin.\n\nYeniden dene"
            textSize = 16f
            gravity = Gravity.CENTER
            setTextColor(Color.DKGRAY)
            setPadding(32, 32, 32, 32)
            visibility = View.GONE
            setOnClickListener { loadErm() }
        }

        root.addView(webView, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ))
        root.addView(progress, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 6, Gravity.TOP
        ))
        root.addView(errorView, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ))
        updateButton = TextView(this).apply {
            text = "Güncellemeleri kontrol et"
            textSize = 13f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.rgb(17, 34, 58))
            setPadding(16, 12, 16, 12)
            setOnClickListener { updater.check(true) { checking ->
                text = if (checking) "Kontrol ediliyor…" else "Güncellemeleri kontrol et"
            } }
        }
        root.addView(updateButton, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        ))
        setContentView(root)
        updater.check(false) { checking ->
            updateButton.text = if (checking) "Kontrol ediliyor…" else "Güncellemeleri kontrol et"
        }

        CookieManager.getInstance().apply {
            setAcceptCookie(true)
            setAcceptThirdPartyCookies(webView, true)
        }
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            loadsImagesAutomatically = true
            javaScriptCanOpenWindowsAutomatically = true
            setSupportMultipleWindows(true)
            cacheMode = WebSettings.LOAD_DEFAULT
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            allowFileAccess = false
            allowContentAccess = false
            userAgentString = userAgentString + " ERMMobile/1.0"
        }
        webView.addJavascriptInterface(LoginBridge(), "ERMRemember")
        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                progress.progress = newProgress
                progress.visibility = if (newProgress >= 100) View.GONE else View.VISIBLE
            }
        }
        webView.webViewClient = object : WebViewClient() {
            override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                errorView.visibility = View.GONE
                progress.visibility = View.VISIBLE
            }
            override fun onPageFinished(view: WebView?, url: String?) {
                CookieManager.getInstance().flush()
                progress.visibility = View.GONE
                if (url?.startsWith("https://erm.teknosin.com.tr/") == true) {
                    webView.evaluateJavascript(rememberLoginScript, null)
                }
            }
            override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
                if (request?.isForMainFrame == true) {
                    errorView.visibility = View.VISIBLE
                    progress.visibility = View.GONE
                }
            }
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val uri = request?.url ?: return false
                return uri.scheme != "https" && uri.scheme != "http"
            }
        }

        if (savedInstanceState != null) webView.restoreState(savedInstanceState) else loadErm()
    }


    private val rememberLoginScript = """
        (function() {
          if (window.__ermRememberInstalled) return;
          window.__ermRememberInstalled = true;
          function fields() {
            var pass = document.querySelector('input[type="password"]');
            if (!pass) return null;
            var candidates = Array.from(document.querySelectorAll('input:not([type]),input[type="text"],input[type="email"],input[type="tel"]'))
              .filter(function(el) { return !el.disabled && el.offsetParent !== null &&
                !/search|filter|captcha/i.test((el.name||'')+' '+(el.id||'')+' '+(el.placeholder||'')); });
            var user = candidates.find(function(el) {
              return /user|login|kullanici|kullanıcı|username|j_username|email/i.test((el.name||'')+' '+(el.id||'')+' '+(el.autocomplete||''));
            }) || candidates.find(function(el) { return el.form === pass.form; }) || candidates[0];
            return user ? {user:user, pass:pass} : null;
          }
          function fill() {
            try {
              var f = fields();
              if (!f || !window.ERMRemember) return false;
              var u = window.ERMRemember.getSavedUsername(), p = window.ERMRemember.getSavedPassword();
              if (u && !f.user.value) { f.user.value=u; f.user.dispatchEvent(new Event('input',{bubbles:true})); f.user.dispatchEvent(new Event('change',{bubbles:true})); }
              if (p && !f.pass.value) { f.pass.value=p; f.pass.dispatchEvent(new Event('input',{bubbles:true})); f.pass.dispatchEvent(new Event('change',{bubbles:true})); }
              return true;
            } catch(e) { return false; }
          }
          function save() {
            try { var f=fields(); if(f && f.user.value && f.pass.value) window.ERMRemember.saveLogin(f.user.value,f.pass.value); } catch(e) {}
          }
          document.addEventListener('submit',save,true);
          document.addEventListener('click',function(e) {
            var b=e.target && e.target.closest ? e.target.closest('button,input[type="submit"],input[type="button"]') : null;
            if(b) setTimeout(save,0);
          },true);
          if(!fill()) { var n=0, t=setInterval(function(){ n++; if(fill() || n>=20) clearInterval(t); },400); }
          if(window.MutationObserver) new MutationObserver(fill).observe(document.documentElement,{childList:true,subtree:true});
        })();
    """.trimIndent()

    private fun loadErm() {
        errorView.visibility = View.GONE
        if (!hasNetwork()) {
            errorView.visibility = View.VISIBLE
            progress.visibility = View.GONE
            return
        }
        webView.loadUrl(ermUrl)
    }

    private fun hasNetwork(): Boolean {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        webView.saveState(outState)
        super.onSaveInstanceState(outState)
    }

    @Deprecated("Deprecated in Android API")
    override fun onBackPressed() {
        if (::webView.isInitialized && webView.canGoBack()) webView.goBack()
        else super.onBackPressed()
    }

    override fun onDestroy() {
        if (::updater.isInitialized) updater.close()
        if (::webView.isInitialized) {
            webView.stopLoading()
            webView.destroy()
        }
        super.onDestroy()
    }
}


private class SecureCredentialStore(context: Context) {
    private val prefs = context.getSharedPreferences("erm_secure_login", Context.MODE_PRIVATE)
    private val alias = "ERM_MOBILE_LOGIN_AES_KEY"
    private val transformation = "AES/GCM/NoPadding"

    @Synchronized fun put(name: String, value: String) {
        try {
            val cipher = Cipher.getInstance(transformation)
            cipher.init(Cipher.ENCRYPT_MODE, key())
            val packed = cipher.iv + cipher.doFinal(value.toByteArray(Charsets.UTF_8))
            prefs.edit().putString(name, Base64.encodeToString(packed, Base64.NO_WRAP)).apply()
        } catch (_: Exception) { }
    }

    @Synchronized fun get(name: String): String {
        return try {
            val encoded = prefs.getString(name, null) ?: return ""
            val packed = Base64.decode(encoded, Base64.NO_WRAP)
            if (packed.size <= 12) return ""
            val cipher = Cipher.getInstance(transformation)
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, packed.copyOfRange(0, 12)))
            String(cipher.doFinal(packed.copyOfRange(12, packed.size)), Charsets.UTF_8)
        } catch (_: Exception) { "" }
    }

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(alias, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance("AES", "AndroidKeyStore")
        gen.init(android.security.keystore.KeyGenParameterSpec.Builder(
            alias,
            android.security.keystore.KeyProperties.PURPOSE_ENCRYPT or android.security.keystore.KeyProperties.PURPOSE_DECRYPT
        ).setBlockModes(android.security.keystore.KeyProperties.BLOCK_MODE_GCM)
         .setEncryptionPaddings(android.security.keystore.KeyProperties.ENCRYPTION_PADDING_NONE)
         .setRandomizedEncryptionRequired(true).build())
        return gen.generateKey()
    }
}
