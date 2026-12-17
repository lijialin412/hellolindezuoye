# Android 实践：从拍照取证到巡检历史

使用 JDK 21，并安装 Android SDK Platform 37。

## 联网查询与运行

1. 在 `room-lab` 运行 `python backend/server.py`，在宿主机打开 `http://127.0.0.1:8765/health` 确认服务启动。
2. 在 Android Studio 打开 `room-lab`，选择 Android 模拟器运行 `app`。首页输入 `A203`，点击「查询设备」。正常场景预期返回 8 台设备。用 `A204` 查询可核对 2 条结果。
3. 从查询结果点开一台设备，核对设备名和地址，完成下方任务后按表单流程拍照并保存。

「打开本地示例设备」可用于离线调试表单。

## 四处 TODO 的位置与要求

在 Android Studio 打开 `room-lab` 后，可全局搜索 `TODO 1` 至 `TODO 4`。建议先补 TODO 2，再补 TODO 1、3、4，因为 App 内拍照和相册选图共用导入流程。

### TODO 1 导入相册照片

- **位置**：[InspectionForm.kt 第 93 行](app/src/main/java/com/example/inspectionlab4/InspectionForm.kt#L93)，`picker` 的选图结果回调。
- **补充内容**：收到选中的 URI 列表后，为每个 URI 提供一个可延迟打开的输入流。通过 `ContentResolver` 读取照片，并把这些输入交给已有的 `addPhotos`，由它统一处理照片数量和文件保存。取消选图时保留现有照片。
- **验收**：先补完 TODO 2，从相册选两张后，表单出现两张缩略图，计数显示 `2 / 3`。

### TODO 2 计算本次可接收的照片数

- **位置**：[InspectionForm.kt 第 65 行](app/src/main/java/com/example/inspectionlab4/InspectionForm.kt#L65)，`addPhotos` 内的 `sources.take(0)` 占位。
- **补充内容**：根据表单中已有的照片数计算剩余名额。只让本次输入中能放进剩余名额的照片进入已有的保存流程。拍照与相册合计最多 3 张。
- **验收**：表单已有一张时，一次从相册选三张，最终仍只有三张。删除一张后可以再补一张。此处未完成时，拍照和相册照片都会被占位逻辑丢弃。

### TODO 3 将巡检记录写入 Room

- **位置**：[InspectionForm.kt 第 162 行](app/src/main/java/com/example/inspectionlab4/InspectionForm.kt#L162)，「保存巡检记录」按钮启动的协程内。
- **补充内容**：使用当前任务的 ID 和设备名，以及表单中的地址、备注、巡检员和照片文件名，构造 `InspectionRecord`。照片字段沿用工程约定，以换行分隔文件名。调用 DAO 保存，成功取得新记录 ID 后，通过已有的 `onSaved` 回调进入对应详情。
- **验收**：填写备注、修改地址并保存，历史列表增加一条记录。回到设备列表，同一任务显示「已完成」。详情内容的核对在 TODO 4 完成后进行。

### TODO 4 按记录 ID 读取详情

- **位置**：[InspectionHistoryScreen.kt 第 58 行](app/src/main/java/com/example/inspectionlab4/InspectionHistoryScreen.kt#L58)，`InspectionDetailScreen` 内固定为 `null` 的记录变量。
- **补充内容**：使用传入的记录 ID 调用 `dao.observeById(id)`，把返回的 Flow 转为 Compose 状态，让已有详情界面渲染这条记录。沿用页面的空数据处理。
- **验收**：重新启动 App，从历史列表打开刚保存的记录，核对设备、地址、备注和照片。若有多条记录，分别打开并确认详情与所点记录对应。

工程已提供联网查询、相机权限和取景界面、照片文件保存工具、Room 表与 DAO、历史列表及导航。

## 验收与提交

1. App 内拍一张，再从相册选两张。尝试超过三张，确认最终显示三张。删除一张再补一张。
2. 填写备注并修改地址，保存后核对详情。退出并重新打开 App，从历史列表再打开同一记录。
3. 在个人 fork 中提交四处 TODO 的修改，并在仓库根目录的 `practice-report.md` 中附上两张截图。一张为保存前的三图表单，一张为重启后从历史打开的详情。用三五句话说明 URI、应用私有文件和 Room 记录之间的关系。
