package com.metatoriworld.metanavigation

import android.content.Context

/** Local-only diagnostic breadcrumbs: static stage labels and exception class names, never credentials or coordinates. */
object KakaoDiagnostics {
    private const val NAME="kakao_diagnostics"
    @Volatile private var installed=false
    fun record(context:Context,stage:String){
        context.getSharedPreferences(NAME,Context.MODE_PRIVATE).edit().putString("stage",stage).commit()
    }
    fun last(context:Context):String?=context.getSharedPreferences(NAME,Context.MODE_PRIVATE).getString("stage",null)
    fun clear(context:Context){
        context.getSharedPreferences(NAME,Context.MODE_PRIVATE).edit().remove("stage").commit()
    }
    @Synchronized fun installHandler(context:Context){
        if(installed)return
        val app=context.applicationContext
        val previous=Thread.getDefaultUncaughtExceptionHandler() ?: return
        Thread.setDefaultUncaughtExceptionHandler{thread,error->
            try{
                val stage=last(app)
                if(stage!=null){
                    val frame=error.stackTrace.firstOrNull()
                    val location=if(frame!=null)" · ${frame.className.substringAfterLast('.')}.${frame.methodName}:${frame.lineNumber}" else ""
                    record(app,"$stage · ${error.javaClass.simpleName}$location")
                }
            }catch(_:Throwable){}
            previous.uncaughtException(thread,error)
        }
        installed=true
    }
}
