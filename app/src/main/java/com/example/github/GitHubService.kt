package com.example.github

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class GitHubRepo(
    val id: Long,
    val name: String,
    val fullName: String,
    val description: String,
    val defaultBranch: String,
    val privateRepo: Boolean,
    val language: String,
    val htmlUrl: String
)

data class GitHubBranch(val name: String, val sha: String)

data class GitHubFileItem(
    val name: String,
    val path: String,
    val type: String, // "file" or "dir"
    val sha: String
)

data class GitHubActionRun(
    val id: Long,
    val name: String,
    val status: String,
    val conclusion: String,
    val htmlUrl: String
)

class GitHubService {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    private fun buildRequest(url: String, token: String): Request.Builder {
        val builder = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
        if (token.isNotBlank()) {
            builder.header("Authorization", "Bearer ${token.trim()}")
        }
        return builder
    }

    private suspend fun execute(request: Request): String = withContext(Dispatchers.IO) {
        client.newCall(request).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                val msg = runCatching { JSONObject(body).optString("message") }.getOrNull()
                throw IllegalStateException(
                    "خطای GitHub (${resp.code}): ${msg.orEmpty().ifBlank { resp.message }}"
                )
            }
            body
        }
    }

    suspend fun listRepos(token: String): List<GitHubRepo> {
        require(token.isNotBlank()) { "برای مشاهده مخازن شخصی، ابتدا توکن GitHub را ثبت کنید." }
        val raw = execute(buildRequest("https://api.github.com/user/repos?sort=updated&per_page=30", token).build())
        val arr = JSONArray(raw)
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                add(
                    GitHubRepo(
                        id = obj.optLong("id"),
                        name = obj.optString("name"),
                        fullName = obj.optString("full_name"),
                        description = obj.optString("description", "").takeIf { it != "null" }.orEmpty(),
                        defaultBranch = obj.optString("default_branch", "main"),
                        privateRepo = obj.optBoolean("private", false),
                        language = obj.optString("language", "").takeIf { it != "null" }.orEmpty(),
                        htmlUrl = obj.optString("html_url", "")
                    )
                )
            }
        }
    }

    suspend fun listBranches(fullName: String, token: String): List<GitHubBranch> {
        val raw = execute(buildRequest("https://api.github.com/repos/$fullName/branches", token).build())
        val arr = JSONArray(raw)
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                add(
                    GitHubBranch(
                        name = obj.optString("name"),
                        sha = obj.optJSONObject("commit")?.optString("sha").orEmpty()
                    )
                )
            }
        }
    }

    suspend fun listContents(fullName: String, path: String, ref: String, token: String): List<GitHubFileItem> {
        val cleanPath = path.trimStart('/')
        val url = "https://api.github.com/repos/$fullName/contents/$cleanPath?ref=$ref"
        val raw = execute(buildRequest(url, token).build())
        val arr = JSONArray(raw)
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                add(
                    GitHubFileItem(
                        name = obj.optString("name"),
                        path = obj.optString("path"),
                        type = obj.optString("type", "file"),
                        sha = obj.optString("sha", "")
                    )
                )
            }
        }.sortedWith(compareBy({ it.type != "dir" }, { it.name.lowercase() }))
    }

    suspend fun readFile(fullName: String, path: String, ref: String, token: String): Pair<String, String> {
        val url = "https://api.github.com/repos/$fullName/contents/${path.trimStart('/')}?ref=$ref"
        val raw = execute(buildRequest(url, token).build())
        val obj = JSONObject(raw)
        val sha = obj.optString("sha", "")
        val encoded = obj.optString("content", "").replace("\n", "")
        val decoded = if (encoded.isNotBlank()) {
            String(Base64.decode(encoded, Base64.DEFAULT), Charsets.UTF_8)
        } else ""
        return decoded to sha
    }

    suspend fun createBranch(fullName: String, newBranch: String, fromSha: String, token: String) {
        val payload = JSONObject()
            .put("ref", "refs/heads/$newBranch")
            .put("sha", fromSha)
        val req = buildRequest("https://api.github.com/repos/$fullName/git/refs", token)
            .post(payload.toString().toRequestBody(jsonMedia))
            .build()
        execute(req)
    }

    suspend fun commitFile(
        fullName: String,
        path: String,
        content: String,
        message: String,
        branch: String,
        existingSha: String?,
        token: String
    ) {
        val encoded = Base64.encodeToString(content.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        val payload = JSONObject()
            .put("message", message)
            .put("content", encoded)
            .put("branch", branch)
        if (!existingSha.isNullOrBlank()) {
            payload.put("sha", existingSha)
        }
        val req = buildRequest("https://api.github.com/repos/$fullName/contents/${path.trimStart('/')}", token)
            .put(payload.toString().toRequestBody(jsonMedia))
            .build()
        execute(req)
    }

    suspend fun createPullRequest(
        fullName: String,
        title: String,
        body: String,
        head: String,
        base: String,
        token: String
    ): String {
        val payload = JSONObject()
            .put("title", title)
            .put("body", body)
            .put("head", head)
            .put("base", base)
        val req = buildRequest("https://api.github.com/repos/$fullName/pulls", token)
            .post(payload.toString().toRequestBody(jsonMedia))
            .build()
        val raw = execute(req)
        return JSONObject(raw).optString("html_url", "")
    }

    suspend fun listActionRuns(fullName: String, token: String): List<GitHubActionRun> {
        val raw = execute(
            buildRequest("https://api.github.com/repos/$fullName/actions/runs?per_page=10", token).build()
        )
        val runs = JSONObject(raw).optJSONArray("workflow_runs") ?: return emptyList()
        return buildList {
            for (i in 0 until runs.length()) {
                val obj = runs.getJSONObject(i)
                add(
                    GitHubActionRun(
                        id = obj.optLong("id"),
                        name = obj.optString("name", "Workflow"),
                        status = obj.optString("status", ""),
                        conclusion = obj.optString("conclusion", "").takeIf { it != "null" }.orEmpty(),
                        htmlUrl = obj.optString("html_url", "")
                    )
                )
            }
        }
    }
}
