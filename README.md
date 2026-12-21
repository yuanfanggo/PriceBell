# PriceBell · 到价铃
Android 8+，允许通知后先试响。按股票代码添加条件，核对返回名称。买入按小于等于，卖出按大于等于。支持整股。行情来自腾讯 qt.gtimg.cn，仅查询代码，规则保存在应用本地。美股按美东时间解析常规行情。请保持网络、系统时间准确，允许后台运行。轮询可能漏过短暂触价。每条规则触发后手动重启，通知最长保留约 60 秒，应用内保留触发报价。
## 构建
安装 JDK 21、ECJ 3.38、Android SDK 35、build-tools 35 和 zip。设置 BUILD_TOOLS 为构建工具目录，ANDROID_JAR 为平台 android.jar 路径，ECJ 为编译器 jar 路径，KEY 为自己的签名 keystore 路径，PASSFILE 为其密码文件路径（密钥与库使用相同密码）。执行 bash build.sh。签名不同需卸载旧版，卸载会清除数据。
## 测试
用 javac -d testout Quote.java tests/Test.java 编译，然后 java -ea -cp testout app.price.bell.Test quotes.txt。quotes.txt 为腾讯接口返回的至少四行有效股票数据，需从 GBK 转为 UTF-8。
