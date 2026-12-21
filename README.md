# PriceBell · 到价铃
Android 8+，允许通知后先试响。按股票代码添加条件，核对返回名称。买入按小于等于，卖出按大于等于。支持整股。行情来自腾讯 qt.gtimg.cn，仅查询代码，规则保存在应用本地。美股按美东时间解析常规行情。请保持网络、系统时间准确，允许后台运行。轮询可能漏过短暂触价。每条规则触发后手动重启，通知最长保留约 60 秒，应用内保留触发报价。
## 构建
安装 JDK 21、ECJ 3.38、Android SDK 35、build-tools 35 和 zip。设置 BUILD_TOOLS 为构建工具目录，ANDROID_JAR 为平台 android.jar 路径，ECJ 为编译器 jar 路径，KEY 为自己的签名 keystore 路径，PASSFILE 为其密码文件路径（密钥与库使用相同密码）。执行 bash build.sh。签名不同需卸载旧版，卸载会清除数据。
## 测试
用 javac -d testout Quote.java tests/Test.java 编译，然后 java -ea -cp testout app.price.bell.Test quotes.txt。quotes.txt 为腾讯接口返回的至少四行有效股票数据，需从 GBK 转为 UTF-8。

## 自动发布

[下载最新版 APK](https://github.com/yuanfanggo/PriceBell/releases/latest/download/PriceBell.apk) · [构建记录](https://github.com/yuanfanggo/PriceBell/actions/workflows/release.yml)

每次推送到 main 后，工作流编译该次推送的最终提交。也可在 Actions 选择 main 手动运行。版本名为 1.N，versionCode 为 N + 1，N 是该工作流的运行编号。请保留工作流路径和运行历史。重新运行同一次构建沿用原版本号。失败后可选择 Re-run all jobs。

仅在仓库的 Actions Secrets 中设置 PRICEBELL_SIGNING，值为原签名库密码、英文冒号及单行 Base64 签名库数据。请离线备份并严格控制仓库写权限。签名任务验证 v1.0 证书，校验失败不会发布。不要把密钥、密码或 Secret 文件提交到 Git。

从 v1.0 升级请直接打开新 APK 覆盖安装。用其他密钥自行签名的版本无法直接切换到此发布版。

## 搜索股票

输入公司名、英文名、拼音首字母或代码，例如「茅台」「腾讯」「Apple」「gzmt」「00700」。停顿 350 毫秒后，搜索词将发送到腾讯 smartbox.gtimg.cn，返回最多 6 个候选项。点选后会填入代码并切换市场。请核对公司、市场及代码后再添加。搜索不可用时仍可手动选市场、输入股票代码。

## 应用内更新

启动或回到前台时检查 GitHub Releases 最新正式版本，自动检查间隔至少 60 秒。也可点「检查更新」。选择「下载安装」后验证包名、版本及原签名，首次安装按系统提示允许到价铃安装应用，返回并确认更新。下载使用应用私有缓存。GitHub 不可访问时仍可使用原有提醒功能。
安装后请打开一次新版。通知权限可用时，首次打开新版会恢复已启用规则的监测，暂停或已触发的规则仍保持停用。

## 金额及查询时间

默认按输入金额除以目标价向下取整，未扣手续费或按交易单位取整，可改为直接输入股数。已保存的股数规则继续生效。

行情按当地时间在沪深 09:30–11:30、13:00–15:00，港股 09:30–12:00、13:00–16:00，美股 09:30–16:00 查询。跳过周末，按 exchange_calendars 4.13.4 内置沪深 2025–2026、港美 2025–2030 的节假日及半日市。超出覆盖年份按工作日时段判断，临时休市可能无法识别。休市期间仅本地判断时间。每轮合并开市标的，请求完成约 10 秒后再查。设备休眠、行情延迟和网络可能导致触价漏报。
