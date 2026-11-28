<html>
<body style="font-family: Arial, 'Microsoft YaHei', sans-serif; font-size: 13px;">
<p>以下 CPT 包词订单与华表投放存在冲突，请及时处理：</p>
<table border="1" cellspacing="0" cellpadding="6" style="border-collapse: collapse;">
    <tr style="background: #f2f3f5;">
        <th>账户</th>
        <th>订单ID</th>
        <th>包断词</th>
        <th>投放日期</th>
        <th>冲突原因</th>
    </tr>
    <#list conflictOrders as c>
    <tr>
        <td>${(c.accountName)!""}（${c.accountId?c}）</td>
        <td>${c.orderId?c}</td>
        <td>${c.keyword}</td>
        <td>${c.period}</td>
        <td>${c.conflictReason}</td>
    </tr>
    </#list>
</table>
<p style="color: #909399;">本邮件由 Phoebe 定时任务自动发送，请勿回复。</p>
</body>
</html>
