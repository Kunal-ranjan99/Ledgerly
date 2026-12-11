package com.ledgerly.app;

import android.app.*;
import android.os.*;
import android.content.*;
import android.content.pm.ApplicationInfo;
import android.graphics.Color;
import android.net.Uri;
import android.print.PrintManager;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import java.net.URI;

public final class MainActivity extends Activity {
    private WebView web;
    private LinearLayout root;
    private String origin;
    private ValueCallback<Uri[]> upload;
    private boolean debug;
    private TextView status;
    private ProgressBar loading;
    private boolean pageFailed;
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        debug=(getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE)!=0;
        root=new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL); root.setBackgroundColor(Color.WHITE);
        root.setOnApplyWindowInsetsListener((v,insets)->{
            if(Build.VERSION.SDK_INT>=30){android.graphics.Insets bars=insets.getInsets(WindowInsets.Type.systemBars());v.setPadding(bars.left,bars.top,bars.right,bars.bottom);}
            else v.setPadding(insets.getSystemWindowInsetLeft(),insets.getSystemWindowInsetTop(),insets.getSystemWindowInsetRight(),insets.getSystemWindowInsetBottom());
            return insets;
        });
        LinearLayout toolbar=new LinearLayout(this);toolbar.setGravity(Gravity.CENTER_VERTICAL);toolbar.setPadding(dp(16),0,dp(8),0);toolbar.setBackgroundColor(Color.rgb(245,246,242));
        status=new TextView(this);status.setText("LEDGERLY  ·  WORKSPACE");status.setTextSize(10);status.setTextColor(Color.rgb(100,119,105));toolbar.addView(status,new LinearLayout.LayoutParams(0,dp(36),1));status.setGravity(Gravity.CENTER_VERTICAL);
        TextView menu=new TextView(this);menu.setText("⋮");menu.setTextSize(25);menu.setGravity(Gravity.CENTER);menu.setContentDescription("Workspace options");toolbar.addView(menu,new LinearLayout.LayoutParams(dp(40),dp(36)));menu.setOnClickListener(v->showMenu(menu));
        root.addView(toolbar);
        loading=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);loading.setMax(100);loading.setProgressTintList(android.content.res.ColorStateList.valueOf(Color.rgb(40,90,69)));loading.setVisibility(View.INVISIBLE);loading.setContentDescription("Loading workspace");root.addView(loading,new LinearLayout.LayoutParams(-1,dp(3)));
        web=new WebView(this);root.addView(web,new LinearLayout.LayoutParams(-1,0,1));setContentView(root);
        web.getSettings().setJavaScriptEnabled(true);web.getSettings().setDomStorageEnabled(true);
        web.getSettings().setAllowFileAccess(false);web.getSettings().setAllowContentAccess(false);
        web.getSettings().setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        web.getSettings().setUserAgentString(web.getSettings().getUserAgentString()+" LedgerlyAndroid/0.1");
        CookieManager.getInstance().setAcceptCookie(true);CookieManager.getInstance().setAcceptThirdPartyCookies(web,false);
        WebView.setWebContentsDebuggingEnabled(debug);
        web.setWebViewClient(new WebViewClient(){
            @Override public boolean shouldOverrideUrlLoading(WebView view,WebResourceRequest req){return !sameOrigin(req.getUrl().toString());}
            @Override public void onPageStarted(WebView view,String url,android.graphics.Bitmap favicon){pageFailed=false;loading.setProgress(0);loading.setVisibility(View.VISIBLE);status.setText("OPENING WORKSPACE…");}
            @Override public void onPageFinished(WebView view,String url){loading.setVisibility(View.INVISIBLE);if(!pageFailed)status.setText("LEDGERLY  ·  "+(origin.startsWith("https:")?"CONNECTED":"LOCAL TEST SERVER"));}
            @Override public void onReceivedError(WebView view,WebResourceRequest req,WebResourceError error){if(req.isForMainFrame()){pageFailed=true;loading.setVisibility(View.INVISIBLE);status.setText("CONNECTION UNAVAILABLE");new AlertDialog.Builder(MainActivity.this).setTitle("Cannot reach your workspace").setMessage("Check your connection and make sure the server is running. Your saved transactions remain on the server.").setPositiveButton("Retry",(d,w)->web.loadUrl(origin)).setNegativeButton("Server settings",(d,w)->configure()).show();}}
        });
        web.setWebChromeClient(new WebChromeClient(){
            @Override public void onProgressChanged(WebView view,int progress){loading.setProgress(progress,true);if(progress>=100||pageFailed)loading.setVisibility(View.INVISIBLE);}
            @Override public boolean onShowFileChooser(WebView view,ValueCallback<Uri[]> callback,FileChooserParams params){if(upload!=null)upload.onReceiveValue(null);upload=callback;Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT);intent.addCategory(Intent.CATEGORY_OPENABLE);intent.setType("*/*");intent.putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"application/pdf","image/png","image/jpeg"});try{startActivityForResult(intent,41);}catch(ActivityNotFoundException e){upload.onReceiveValue(null);upload=null;return false;}return true;}
        });
        web.setDownloadListener((url,agent,disposition,mime,length)->{
            if(!sameOrigin(url))return;
            try{DownloadManager.Request req=new DownloadManager.Request(Uri.parse(url));String cookies=CookieManager.getInstance().getCookie(url);if(cookies!=null)req.addRequestHeader("Cookie",cookies);req.setMimeType(mime);req.setTitle(URLUtil.guessFileName(url,disposition,mime));req.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);req.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS,URLUtil.guessFileName(url,disposition,mime));((DownloadManager)getSystemService(DOWNLOAD_SERVICE)).enqueue(req);Toast.makeText(this,"Saving to Downloads",Toast.LENGTH_SHORT).show();}catch(Exception e){Toast.makeText(this,"Download unavailable. Use your browser to export.",Toast.LENGTH_LONG).show();}
        });
        origin=getPreferences(MODE_PRIVATE).getString("server","");if(origin.isEmpty())configure();else web.loadUrl(origin);
    }
    private int dp(int n){return (int)(n*getResources().getDisplayMetrics().density+.5f);}
    private boolean sameOrigin(String value){try{URI a=new URI(origin),b=new URI(value);return a.getScheme().equalsIgnoreCase(b.getScheme())&&a.getHost().equalsIgnoreCase(b.getHost())&&a.getPort()==b.getPort();}catch(Exception e){return false;}}
    private void showMenu(View anchor){PopupMenu p=new PopupMenu(this,anchor);p.getMenu().add("Refresh");p.getMenu().add("Print current report");p.getMenu().add("Server settings");p.setOnMenuItemClickListener(item->{switch(item.getTitle().toString()){case "Refresh":web.reload();break;case "Print current report":((PrintManager)getSystemService(PRINT_SERVICE)).print("Ledgerly report",web.createPrintDocumentAdapter("Ledgerly report"),null);break;default:configure();}return true;});p.show();}
    private void configure(){EditText input=new EditText(this);input.setSingleLine(true);input.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI);input.setHint("https://finance.yourcompany.com");input.setText(origin==null||origin.isEmpty()?(debug?"http://10.0.2.2:8787":""):origin);LinearLayout box=new LinearLayout(this);box.setPadding(dp(22),dp(12),dp(22),dp(12));box.addView(input,new LinearLayout.LayoutParams(-1,-2));AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Connect to your workspace").setMessage(debug?"Enter your local server address. On a phone, use the computer’s LAN IP. The emulator uses 10.0.2.2.":"Enter the HTTPS address supplied by your administrator.").setView(box).setPositiveButton("Connect",null).setNegativeButton("Cancel",null).create();dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{try{URI uri=new URI(input.getText().toString().trim());if(uri.getHost()==null||uri.getUserInfo()!=null||uri.getQuery()!=null||uri.getFragment()!=null||!("https".equals(uri.getScheme())||(debug&&"http".equals(uri.getScheme())))||!(uri.getPath().isEmpty()||uri.getPath().equals("/")))throw new Exception();String next=uri.getScheme()+"://"+uri.getRawAuthority();if(!next.equals(origin)){CookieManager.getInstance().removeAllCookies(null);web.clearHistory();web.clearCache(true);}origin=next;getPreferences(MODE_PRIVATE).edit().putString("server",origin).apply();web.loadUrl(origin);dialog.dismiss();}catch(Exception e){input.setError(debug?"Enter a valid http:// or https:// server address":"Enter a valid https:// server address");}}));dialog.show();}
    @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(request==41&&upload!=null){upload.onReceiveValue(result==RESULT_OK&&data!=null?new Uri[]{data.getData()}:null);upload=null;}}
    @Override public void onBackPressed(){if(web.canGoBack())web.goBack();else new AlertDialog.Builder(this).setTitle("Close Ledgerly?").setPositiveButton("Close",(d,w)->finish()).setNegativeButton("Stay",null).show();}
    @Override protected void onDestroy(){if(upload!=null)upload.onReceiveValue(null);web.destroy();super.onDestroy();}
}
