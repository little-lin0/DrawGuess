// 在 game.js 中找到 exitGame 函数,将其替换为以下代码:

// 退出游戏
function exitGame() {
    if (confirm('确定要退出游戏吗？')) {
        // 如果是服务器模式,关闭WebSocket服务器
        if (isServer && typeof AndroidBridge !== 'undefined' && typeof AndroidBridge.closeServer === 'function') {
            console.log('请求Android关闭WebSocket服务器');
            AndroidBridge.closeServer();
        }

        // 关闭WebSocket连接
        if (ws) {
            ws.close();
        }

        // 返回首页
        window.location.href = 'index.html';
    }
}
1