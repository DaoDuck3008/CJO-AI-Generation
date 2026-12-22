# Hợp đồng Journey cho trợ lý

**Bản v1.** Hợp đồng mô tả JSON mà DeepSeek dùng để đề xuất graph và gửi qua `validate_journey`. Các quy tắc dựa trên `JourneyGraphRequestReader`, `JourneyGraphValidator`, `JourneyNodeConfig` và `ProfileConditionValidator`. Quy tắc dành riêng cho agent được ghi rõ bên dưới.

## Khi nào lấy hợp đồng

- System prompt yêu cầu gọi `get_journey_contract` trước khi tạo hoặc sửa graph. Tool trả phiên bản hiện hành và quy tắc dưới đây. Backend giữ kết quả trong ngữ cảnh của các vòng gọi model tiếp theo khi còn làm việc với graph.
- Nếu ngữ cảnh được rút gọn và hợp đồng đã bị bỏ, hoặc phiên bản hợp đồng đã thay đổi, agent lấy lại hợp đồng trước khi đề xuất graph. Tra cứu Journey hoặc hỏi tiến độ chỉ cần các tool đọc tương ứng.
- Agent tra ID Segment, CDPField, template và kết nối qua tool. Nếu có nhiều kết quả cùng phù hợp hoặc còn thiếu dữ kiện quan trọng như ngày giờ bắt đầu, agent hỏi người dùng. Sau khi dựng graph, gọi validator và sửa theo lỗi cụ thể trước khi lưu đề xuất.

## JSON đầu vào

| Trường       | Kiểu và quy tắc                                                                                                                                                     |
| ------------ | ------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `timeZone`   | Chuỗi IANA được backend chấp nhận. Gửi tường minh, ví dụ `Asia/Ho_Chi_Minh`. Khi vắng, backend mặc định dùng múi giờ này.                                           |
| `segmentIds` | Mảng số nguyên dương lấy từ danh mục. Chọn ít nhất một Segment cho đề xuất hoàn chỉnh.                                                                              |
| `nodes`      | Mảng node. Mỗi node có `id` UUID, `type` thuộc bảng bên dưới, `label` từ 1 đến 255 ký tự, `position: {x, y}` với hai số hữu hạn, và `configuration` đúng loại node. |
| `edges`      | Mảng cạnh. Mỗi cạnh có `sourceNodeId`, `branchKey`, `targetNodeId` và `terminal`.                                                                                   |

Gửi graph phẳng theo API editor. Các trường `metadata`, `segmentSnapshots`, trạng thái vận hành và revision nằm ngoài JSON graph này. ID tài nguyên là số JSON, ID node và nhánh là chuỗi UUID. Enum dùng đúng giá trị trong hợp đồng. Giữ ID node và nhánh hiện có khi chỉnh nội dung hoặc đổi thứ tự. Dùng UUID mới khi thêm node hoặc nhánh.

## Cấu hình node và cổng ra

| `type`              | `configuration`                                                                                                                                                                                                      | Cổng ra                                                      |
| ------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------ |
| `SCHEDULED`         | `startAt` là thời điểm bắt đầu ISO 8601 có offset hoặc `Z`.                                                                                                                                                          | `NEXT`                                                       |
| `RECURRING`         | `schedules` có ít nhất một mục `{startAt, frequency}`. `frequency` là `DAILY`, `WEEKLY` hoặc `MONTHLY`. `endAt` tùy chọn, sau mọi `startAt`. Agent giữ tối đa 100 mốc theo giới hạn của bộ tính lịch.                | `NEXT`                                                       |
| `WAIT_DURATION`     | `amount` là số nguyên dương. `unit` là `MINUTES`, `HOURS`, `DAYS`, `WEEKS` hoặc `MONTHS`.                                                                                                                            | `NEXT`                                                       |
| `WAIT_UNTIL_TIME`   | `untilAt` là thời điểm tuyệt đối theo cùng định dạng với `startAt`.                                                                                                                                                  | `NEXT`                                                       |
| `CHECK_CONDITION`   | `paths` có 1–10 mục `{id, label, expression}`. ID UUID duy nhất trong node. Backend xét theo thứ tự mảng và chọn nhánh đầu tiên khớp.                                                                                | Mỗi `paths[].id` và `NOT_MATCHING` khi không nhánh nào khớp. |
| `CHECK_INTERACTION` | `eventType` là `VIEWED`, `CLICKED` hoặc `SEND_RESULT`. Chỉ `SEND_RESULT` cần `sendStatus` là `SUCCESS` hoặc `FAILED`. Bỏ `sourceSendNodeId` trong graph agent tạo để backend suy ra.               | `TRUE` và `FALSE`                                            |
| `EMAIL`, `ZNS`      | `connectorId`, `templateId` và `templateVersion` là số nguyên dương. Kết nối và mẫu phải đúng kênh, đúng phiên bản và bản mẫu phải gắn với kết nối đã chọn. Dùng trạng thái cấu hình và chế độ giả lập theo catalog. | `NEXT`                                                       |

Thời gian nhập theo giờ Việt Nam như 10:30 ngày 25/01/2027 được biểu diễn thành `2027-01-25T10:30:00+07:00` hoặc `2027-01-25T03:30:00Z`. Với lịch lặp, `timeZone` được dùng để tính kỳ theo giờ địa phương. Khi người dùng nói thời điểm tương đối, tính từ “Thời điểm hiện tại” trong tin mới nhất hoặc hỏi lại nếu chưa rõ.

### Biểu thức điều kiện

`expression` có `mode: "ALL"` hoặc `"ANY"` và mảng `conditions` từ 1 đến 30 mục. Mỗi mục có `fieldId` là ID CDPField, `operator` và `values` là mảng chuỗi. Ví dụ `{"mode":"ALL","conditions":[{"fieldId":17,"operator":"GTE","values":["3"]}]}` hợp lệ về kiểu nếu field 17 là kiểu số.

| Toán tử                  | Số giá trị và kiểu field                      |
| ------------------------ | --------------------------------------------- |
| `EQ`, `NE`               | Một giá trị theo kiểu field.                  |
| `IN`                     | 1–100 giá trị theo kiểu field.                |
| `GT`, `GTE`, `LT`, `LTE` | Một giá trị. Dùng cho số, ngày hoặc ngày giờ. |
| `EMPTY`, `NOT_EMPTY`     | Gửi `values: []`.                             |

Mã hóa số trong chuỗi, ví dụ `"3"` hoặc `"10.5"`, boolean `"true"` hoặc `"false"`, ngày `"2027-01-25"`, ngày giờ ISO 8601 có offset. Các giá trị so sánh phải có nội dung. Field thiếu chỉ được xét qua toán tử kiểm tra rỗng. Khi tra field, lấy kiểu và các ràng buộc hiện hành trước khi dựng biểu thức.

### Cạnh và nguồn tương tác

1. Graph hoàn chỉnh có đúng một Starter thuộc loại `SCHEDULED` hoặc `RECURRING`. Starter không có cạnh đi vào. Các node còn lại phải đi tới được từ Starter. Luồng thực thi theo cạnh, độc lập với thứ tự trong mảng `nodes` và tọa độ.
2. ID node duy nhất. Hai đầu cạnh phải thuộc graph. Mỗi cặp `(sourceNodeId, branchKey)` có tối đa một cạnh. Graph không có chu trình hoặc cạnh tự nối.
3. Cạnh đi tiếp có `terminal: false` và `targetNodeId` là UUID đích. Cạnh kết thúc có `terminal: true` và `targetNodeId: null`. Các cổng CHECK cần khai báo một trong hai. Với các node có cổng `NEXT`, bỏ cạnh ra thể hiện node cuối.
4. Với `CHECK_INTERACTION`, backend lần ngược từng đường đi và lấy bước gửi gần nhất. Mọi đường phải có cùng một bước gửi nguồn. `VIEWED` (khách mở email, chỉ là tín hiệu gần đúng) và `CLICKED` (khách bấm nút theo dõi) yêu cầu nguồn `EMAIL`. Với `CLICKED`, mẫu của bước nguồn phải có nút theo dõi `data-cjo-track` thì mới phát hành được. `SEND_RESULT` hỗ trợ nguồn `EMAIL` hoặc `ZNS`.

## Ví dụ graph đầy đủ

Giả sử tool tra được Segment 12, kết nối Email 3 và mẫu Email 20 phiên bản 1 gắn với kết nối đó. Sau khi gửi, Journey đợi hai ngày rồi kiểm tra click. Hai nhánh kết thúc tường minh.

```json
{
  "timeZone": "Asia/Ho_Chi_Minh",
  "segmentIds": [12],
  "nodes": [
    {
      "id": "00000000-0000-4000-8000-000000000001",
      "type": "SCHEDULED",
      "label": "Bắt đầu theo lịch",
      "position": { "x": 0, "y": 0 },
      "configuration": { "startAt": "2027-01-25T10:30:00+07:00" }
    },
    {
      "id": "00000000-0000-4000-8000-000000000002",
      "type": "EMAIL",
      "label": "Gửi email bảo dưỡng",
      "position": { "x": 400, "y": 0 },
      "configuration": {
        "connectorId": 3,
        "templateId": 20,
        "templateVersion": 1
      }
    },
    {
      "id": "00000000-0000-4000-8000-000000000003",
      "type": "WAIT_DURATION",
      "label": "Đợi hai ngày",
      "position": { "x": 800, "y": 0 },
      "configuration": { "amount": 2, "unit": "DAYS" }
    },
    {
      "id": "00000000-0000-4000-8000-000000000004",
      "type": "CHECK_INTERACTION",
      "label": "Kiểm tra khách đã click",
      "position": { "x": 1200, "y": 0 },
      "configuration": { "eventType": "CLICKED" }
    }
  ],
  "edges": [
    {
      "sourceNodeId": "00000000-0000-4000-8000-000000000001",
      "branchKey": "NEXT",
      "targetNodeId": "00000000-0000-4000-8000-000000000002",
      "terminal": false
    },
    {
      "sourceNodeId": "00000000-0000-4000-8000-000000000002",
      "branchKey": "NEXT",
      "targetNodeId": "00000000-0000-4000-8000-000000000003",
      "terminal": false
    },
    {
      "sourceNodeId": "00000000-0000-4000-8000-000000000003",
      "branchKey": "NEXT",
      "targetNodeId": "00000000-0000-4000-8000-000000000004",
      "terminal": false
    },
    {
      "sourceNodeId": "00000000-0000-4000-8000-000000000004",
      "branchKey": "TRUE",
      "targetNodeId": null,
      "terminal": true
    },
    {
      "sourceNodeId": "00000000-0000-4000-8000-000000000004",
      "branchKey": "FALSE",
      "targetNodeId": null,
      "terminal": true
    }
  ]
}
```

Với `CHECK_CONDITION` có hai nhánh, `edges` cần ba cổng từ node đó. Hai `branchKey` đầu lấy từ hai UUID trong `paths`, cổng còn lại dùng `NOT_MATCHING`. Thứ tự xét lấy từ `paths`, độc lập với thứ tự các cạnh.

## Kiểm tra và sửa đề xuất

Gọi `validate_journey` với `{mode, graph}`. Dùng `DRAFT` khi đánh giá graph sẽ lưu vào bản nháp. Dùng `PUBLISH` để kiểm tra mức hoàn chỉnh khi người dùng muốn cấu hình sẵn sàng phát hành. Các thiếu sót như cổng CHECK trống có thể là cảnh báo ở `DRAFT` và thành lỗi ở `PUBLISH`. Kết quả kiểm tra không phát hành Journey.

Kết quả có `valid`, `issues` và `interactionSources`. Mỗi issue có `code`, `message`, `severity` và các trường định vị `nodeId`, `branchKey` hoặc `path` khi áp dụng. Graph sai định dạng trả `INVALID_JSON` và đường dẫn trường.

| Mã ví dụ                                                                                      | Hành động của agent                                                                  |
| --------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------ |
| `STARTER_REQUIRED`, `STARTER_DUPLICATE`, `EDGE_INTO_STARTER`                                  | Kiểm tra đúng một Starter và xóa cạnh đi vào Starter. Hỏi lịch nếu chưa có.          |
| `GRAPH_CYCLE`, `NODE_UNREACHABLE`                                                             | Kiểm tra đường nối. Hỏi người dùng nếu sửa cạnh sẽ làm thay đổi nghiệp vụ chưa rõ.   |
| `BRANCH_UNCONNECTED`, `BRANCH_INVALID`, `BRANCH_DUPLICATE`                                    | Kiểm tra cổng sinh từ loại node và điền mỗi nhánh CHECK bằng một đích hoặc kết thúc. |
| `CONDITION_PATH_LIMIT`, `CONDITION_EXPRESSION_INVALID`                                        | Kiểm tra số nhánh, kiểu field, toán tử và số giá trị.                                |
| `INTERACTION_SOURCE_REQUIRED`, `INTERACTION_SOURCE_AMBIGUOUS`, `INTERACTION_CHANNEL_MISMATCH` | Đối chiếu bước gửi gần nhất trên từng đường và kênh của sự kiện.                     |
| `SEGMENT_NOT_FOUND`, `TEMPLATE_VERSION_NOT_FOUND`, `TEMPLATE_CONNECTOR_MISMATCH`              | Tra lại catalog và làm rõ lựa chọn khi có nhiều tài nguyên phù hợp.                  |

Agent sửa theo issue rồi gọi validator lại trong giới hạn của lượt. Nếu còn thiếu quyết định của người dùng, hỏi tại điểm cần làm rõ. Khi người dùng áp dụng đề xuất, backend kiểm tra revision và graph theo nghiệp vụ lưu bản nháp.
