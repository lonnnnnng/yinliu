# R8 混淆与资源压缩已开启。依赖库(Compose、Room、Media3、OkHttp、
# kotlinx-serialization、quickjs-kt)均自带 consumer rules,无需额外 keep。
# quickjs-kt 的 JNI 入口(com.dokar.quickjs.*)由其 AAR 内置规则保留。
# 本项目的 JSON 编解码全部使用显式 serializer() 调用,不走反射。

# 排查混淆问题时的辅助配置:
# -keepattributes SourceFile,LineNumberTable
# -printconfiguration build/outputs/mapping/release/configuration.txt
