package net.etech21

import io.ktor.server.application.*
import io.ktor.server.engine.*
import io.ktor.server.netty.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import io.ktor.server.thymeleaf.*
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver
import java.sql.DriverManager

fun main() {
    embeddedServer(Netty, port = 8083, host = "0.0.0.0") {
        install(Thymeleaf) {
            setTemplateResolver(ClassLoaderTemplateResolver().apply {
                prefix = "templates/"
                suffix = ".html"
                characterEncoding = "utf-8"
            })
        }

        routing {
            get("/") {
                val qZip = call.request.queryParameters["q"] ?: ""
                val qAddr = call.request.queryParameters["addr"] ?: ""
                // 明示的に Java の List に変換して渡す（Thymeleafとの相性対策）
                val rows = mutableListOf<Map<String, String>>()

                try {
                    if (qZip.isNotEmpty() || qAddr.isNotEmpty()) {
                        // 1. ドライバを明示的にロード（これがないと getConnection で失敗することがあります）
                        Class.forName("com.mysql.cj.jdbc.Driver")
                        
                        val url = "jdbc:mysql://127.0.0.1:3306/zipcode_db?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Tokyo"
                        DriverManager.getConnection(url, "cocozip", "BB4-QerHVORyNIzr").use { conn ->
                            val sql = if (qZip.isEmpty()) 
                                "SELECT * FROM zipcode WHERE CONCAT(prefectures, city, town) LIKE ? LIMIT 100"
                            else 
                                "SELECT * FROM zipcode WHERE zipcode LIKE ? LIMIT 100"
                            
                            conn.prepareStatement(sql).use { stmt ->
                                stmt.setString(1, if (qZip.isEmpty()) "%$qAddr%" else "$qZip%")
                                val rs = stmt.executeQuery()
                                while (rs.next()) {
                                    rows.add(mapOf(
                                        "zipcode" to (rs.getString("zipcode") ?: ""),
                                        "prefectures" to (rs.getString("prefectures") ?: ""),
                                        "city" to (rs.getString("city") ?: ""),
                                        "town" to (rs.getString("town") ?: "")
                                    ))
                                }
                            }
                        }
                    }
                    call.respond(ThymeleafContent("index", mapOf(
                        "qZip" to qZip,
                        "qAddr" to qAddr,
                        "rows" to rows.toList() // KotlinのListとして確定
                    )))
                } catch (e: Exception) {
                    // 500エラーの代わりにエラー内容を表示
                    call.respondText("DB Error: ${e.message}\n${e.stackTraceToString()}", status = io.ktor.http.HttpStatusCode.InternalServerError)
                }
            }
        }
    }.start(wait = true)
}
