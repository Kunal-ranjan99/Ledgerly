package com.ledgerly.app

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.*
import java.io.File
import org.json.JSONObject

class NativeFlowTest {
    @get:Rule val compose=createComposeRule()
    private lateinit var server:MockWebServer
    private lateinit var model:WorkspaceModel
    private val app=ApplicationProvider.getApplicationContext<Application>()
    @Before fun setup(){app.getSharedPreferences("native-session",0).edit().clear().commit();app.getSharedPreferences("native-settings",0).edit().clear().commit();server=MockWebServer();server.start();model=WorkspaceModel(app);model.changeServer(server.url("/").toString());compose.setContent{LedgerlyTheme(model.dark){LedgerlyApp(model)}}}
    @After fun close(){server.shutdown()}
    private fun response(json:String)=MockResponse().setHeader("Content-Type","application/json").setBody(json)
    private fun screenshot(name:String){compose.waitForIdle();val file=File(app.getExternalFilesDir(null),"$name.png");file.outputStream().use{compose.onAllNodes(isRoot()).onLast().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG,100,it)}}
    @Test fun signInValidationAndNativeDashboard(){
        screenshot("01-native-sign-in")
        compose.onNodeWithText("Sign in to workspace").performScrollTo().performClick()
        compose.onNodeWithText("Enter your email and password.").assertExists()
        val user="""{"id":"user1","name":"Test Owner","email":"test@example.com","role":"owner","active":true,"orgs":[]}"""
        server.enqueue(response("""{"user":$user,"csrf":"test-csrf"}""").addHeader("Set-Cookie","ledgerly=test-cookie; HttpOnly; Path=/"))
        server.enqueue(response("""{"user":$user,"csrf":"test-csrf","organisations":[{"id":"org1","name":"Studio workspace"}]}"""))
        val state=JSONObject(androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().context.assets.open("native-state.json").bufferedReader().readText()).put("user",JSONObject(user)).put("asof",today())
        server.enqueue(response(state.toString()))
        compose.onNodeWithText("Email address").performScrollTo().performTextInput("test@example.com")
        compose.onNodeWithText("Password").performScrollTo().performTextInput("test-password-123")
        compose.onNodeWithText("Sign in to workspace").performScrollTo().performClick()
        compose.waitUntil(15000){model.data.rows("loans").isNotEmpty()}
        compose.onNodeWithText("A clearer picture, Test.").assertExists()
        screenshot("02-native-dashboard")
        compose.onNodeWithText("Loans",useUnmergedTree=true).performClick()
        compose.onNodeWithText("Studio expansion").assertExists()
        screenshot("03-native-loans")
        compose.onNodeWithText("Studio expansion").performClick()
        compose.onNodeWithText("Record repayment").assertExists()
        screenshot("04-native-loan-detail")
        compose.runOnIdle{model.closePanel();model.navigate("reports")}
        compose.onNodeWithText("Know where you stand.").assertExists()
        screenshot("05-native-reports")
        compose.runOnIdle{model.toggleTheme();model.navigate("home")}
        screenshot("06-native-dark-dashboard")
        val first=server.takeRequest();Assert.assertEquals("/api/login",first.path)
        val session=server.takeRequest();Assert.assertEquals("ledgerly=test-cookie",session.getHeader("Cookie"))
        server.takeRequest()
    }
}
