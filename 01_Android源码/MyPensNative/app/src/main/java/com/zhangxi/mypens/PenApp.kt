package com.zhangxi.mypens

import android.app.Application
import com.zhangxi.mypens.data.AgentHttpServer

/**
 * 进程入口：启动只监听 127.0.0.1 的本机 HTTP 接口。
 * 服务随进程存活，App 被系统回收后连接会被拒绝（不做常驻前台服务）。
 */
class PenApp : Application() {
    override fun onCreate() {
        super.onCreate()
        AgentHttpServer.start(this)
    }
}
