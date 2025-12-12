// 游戏配置
const DEFAULT_WORDS = [
    '苹果', '汽车', '房子', '太阳', '月亮',
    '星星', '树木', '花朵', '猫咪', '狗狗',
    '飞机', '船只', '自行车', '电脑', '手机',
    '书本', '铅笔', '杯子', '眼镜', '帽子'
];

// 当前使用的词库（从localStorage加载或使用默认）
let WORDS = JSON.parse(localStorage.getItem('customWords')) || [...DEFAULT_WORDS];

const isAndroidHost = typeof AndroidBridge !== 'undefined' || window.location.protocol === 'file:';

const COLORS = [
    { name: '黑色', value: '#000000' },
    { name: '红色', value: '#FF0000' },
    { name: '绿色', value: '#00FF00' },
    { name: '蓝色', value: '#0000FF' },
    { name: '黄色', value: '#FFFF00' },
    { name: '品红', value: '#FF00FF' },
    { name: '青色', value: '#00FFFF' },
    { name: '白色', value: '#FFFFFF' }
];

const SIZES = [
    { name: '细', value: 3 },
    { name: '中', value: 8 },
    { name: '粗', value: 15 }
];

// 游戏状态
let ws = null;
let canvas = null;
let ctx = null;
let isDrawing = false;
let currentColor = '#000000';
let currentSize = 8;
let currentTool = 'pen'; // 'pen' 或 'eraser'
let isDrawer = false;
let isServer = false;
let playerName = '';
let currentWord = '';
let peerConnected = false;
let players = new Map(); // 存储所有玩家信息
let hasRepliedToJoin = false; // 标记是否已经回复过JOIN消息，避免循环

// 轮数管理
let totalRounds = 3; // 总轮数
let currentRound = 0; // 当前轮数（0表示未开始）
let serverStartsAsDrawer = true; // 服务器是否作为第一轮画家

// 准备确认机制
let readyPlayers = new Set(); // 已准备的玩家
let waitingForReady = false; // 是否在等待玩家准备

// 撤销/重做功能
let drawHistory = [];
let historyStep = -1;
const MAX_HISTORY = 50;

// 计时器
let gameTimer = null;
let timeRemaining = 60;
const GAME_TIME = 60; // 游戏时长（秒）
let isPaused = false;
let canPause = false;

// 音效控制
let soundEnabled = localStorage.getItem('soundEnabled') !== 'false'; // 默认开启
const sounds = {
    connect: createSound(440, 0.1, 'sine'),
    start: createSound(523, 0.15, 'sine'),
    correct: createSound([523, 659, 784], 0.2, 'sine'),
    wrong: createSound(220, 0.1, 'sine'),
    tick: createSound(800, 0.05, 'sine'),
    timeout: createSound([392, 330, 294], 0.2, 'sine')
};

// 创建音效（使用Web Audio API）
function createSound(frequency, duration, type = 'sine') {
    return () => {
        if (!soundEnabled) return;

        const audioContext = new (window.AudioContext || window.webkitAudioContext)();
        const frequencies = Array.isArray(frequency) ? frequency : [frequency];

        frequencies.forEach((freq, index) => {
            setTimeout(() => {
                const oscillator = audioContext.createOscillator();
                const gainNode = audioContext.createGain();

                oscillator.connect(gainNode);
                gainNode.connect(audioContext.destination);

                oscillator.frequency.value = freq;
                oscillator.type = type;

                gainNode.gain.setValueAtTime(0.3, audioContext.currentTime);
                gainNode.gain.exponentialRampToValueAtTime(0.01, audioContext.currentTime + duration);

                oscillator.start(audioContext.currentTime);
                oscillator.stop(audioContext.currentTime + duration);
            }, index * 100);
        });
    };
}

// 获取URL参数
function getUrlParams() {
    const params = new URLSearchParams(window.location.search);
    return {
        role: params.get('role'),
        name: params.get('name'),
        server: params.get('server'),
        rounds: params.get('rounds')
    };
}

// 初始化
window.onload = function() {
    const params = getUrlParams();
    playerName = params.name || '玩家';
    isServer = params.role === 'server';

    // 如果是服务器，获取轮数设置
    if (isServer && params.rounds) {
        totalRounds = parseInt(params.rounds) || 3;
        document.getElementById('totalRounds').textContent = totalRounds;
        document.getElementById('roundDisplay').style.display = 'block';
    }

    document.getElementById('playerName').textContent = `昵称: ${playerName}`;

    // 添加自己到玩家列表
    players.set('me', { name: playerName, status: 'online', role: null });

    // 初始化玩家列表显示
    updatePlayersList();

    initCanvas();
    initColorPalette();
    initSizeSelector();
    initSoundControl();
    updateWordCount();

    // 如果是服务器，显示词库管理
    if (isServer) {
        document.getElementById('wordBankSection').style.display = 'block';
        initServer();
    } else {
        initClient(params.server);
    }
};

// 初始化音效控制
function initSoundControl() {
    const toggle = document.getElementById('soundToggle');
    if (soundEnabled) {
        toggle.classList.add('active');
    } else {
        toggle.classList.remove('active');
    }
}

// 切换音效
function toggleSound() {
    soundEnabled = !soundEnabled;
    localStorage.setItem('soundEnabled', soundEnabled);
    const toggle = document.getElementById('soundToggle');
    if (soundEnabled) {
        toggle.classList.add('active');
        sounds.connect();
    } else {
        toggle.classList.remove('active');
    }
}

// 更新词库数量显示
function updateWordCount() {
    document.getElementById('wordCount').textContent = WORDS.length;
}

// 打开词库管理器
function openWordBankManager() {
    // 跳转到词库管理页面
    window.location.href = 'wordbank.html';
}

// 显示通知
function showNotification(message, type = 'info', duration = 3000) {
    const notification = document.getElementById('notification');
    notification.textContent = message;
    notification.className = 'notification ' + type;
    notification.style.display = 'block';

    setTimeout(() => {
        notification.style.display = 'none';
    }, duration);
}

// 更新玩家列表
function updatePlayersList() {
    const playersList = document.getElementById('playersList');
    const playerCount = document.getElementById('playerCount');
    playersList.innerHTML = '';

    // 更新玩家数量
    playerCount.textContent = players.size;

    players.forEach((player, id) => {
        const playerItem = document.createElement('div');
        playerItem.className = 'player-item';

        // 根据角色添加样式类
        if (player.role === 'drawer') {
            playerItem.classList.add('is-drawer');
        } else if (player.role === 'guesser') {
            playerItem.classList.add('is-guesser');
        }

        // 创建头像
        const avatar = document.createElement('div');
        avatar.className = 'player-avatar';
        if (player.role === 'drawer') {
            avatar.classList.add('drawer');
        } else if (player.role === 'guesser') {
            avatar.classList.add('guesser');
        }
        avatar.textContent = player.name.charAt(0).toUpperCase();

        // 添加角色徽章
        if (player.role) {
            const badge = document.createElement('div');
            badge.className = 'player-role-badge';
            badge.textContent = player.role === 'drawer' ? '🎨' : '💭';
            badge.title = player.role === 'drawer' ? '画家' : '猜词者';
            avatar.appendChild(badge);
        }

        // 创建名字
        const name = document.createElement('div');
        name.className = 'player-name';
        name.textContent = id === 'me' ? `${player.name} (我)` : player.name;

        // 创建状态
        const status = document.createElement('div');
        status.className = 'player-status';
        if (player.status !== 'online') {
            status.classList.add('offline');
        }

        const statusDot = document.createElement('span');
        statusDot.className = 'player-status-dot';

        const statusText = document.createElement('span');
        statusText.textContent = player.status === 'online' ? '在线' : '离线';

        status.appendChild(statusDot);
        status.appendChild(statusText);

        playerItem.appendChild(avatar);
        playerItem.appendChild(name);
        playerItem.appendChild(status);
        playersList.appendChild(playerItem);
    });
}

// 初始化画布
function initCanvas() {
    canvas = document.getElementById('drawCanvas');
    ctx = canvas.getContext('2d');

    // 设置画布大小
    resizeCanvas();
    window.addEventListener('resize', resizeCanvas);

    // 绘画事件
    canvas.addEventListener('mousedown', startDrawing);
    canvas.addEventListener('mousemove', draw);
    canvas.addEventListener('mouseup', stopDrawing);
    canvas.addEventListener('mouseout', stopDrawing);

    // 触摸事件
    canvas.addEventListener('touchstart', handleTouch);
    canvas.addEventListener('touchmove', handleTouch);
    canvas.addEventListener('touchend', stopDrawing);

    // 清空画布
    ctx.fillStyle = 'white';
    ctx.fillRect(0, 0, canvas.width, canvas.height);
}

function resizeCanvas() {
    const container = canvas.parentElement;
    const rect = container.getBoundingClientRect();
    // 使用容器的实际宽高，留出少量边距
    const size = Math.min(rect.width - 10, rect.height - 10, 1200);

    // 保存当前画布内容
    const tempCanvas = document.createElement('canvas');
    const tempCtx = tempCanvas.getContext('2d');
    tempCanvas.width = canvas.width;
    tempCanvas.height = canvas.height;
    tempCtx.drawImage(canvas, 0, 0);

    const oldWidth = canvas.width;
    const oldHeight = canvas.height;

    canvas.width = size;
    canvas.height = size;

    ctx.fillStyle = 'white';
    ctx.fillRect(0, 0, canvas.width, canvas.height);

    // 恢复画布内容（如果之前有内容）
    if (oldWidth > 0 && oldHeight > 0) {
        ctx.drawImage(tempCanvas, 0, 0, oldWidth, oldHeight, 0, 0, size, size);
    } else {
        // 仅在初始化时保存初始状态
        saveCanvasState();
    }
}

// 初始化颜色面板
function initColorPalette() {
    const palette = document.getElementById('colorPalette');
    COLORS.forEach((color, index) => {
        const btn = document.createElement('div');
        btn.className = 'color-btn' + (index === 0 ? ' active' : '');
        btn.style.backgroundColor = color.value;
        btn.title = color.name;
        btn.onclick = () => selectColor(color.value, btn);
        palette.appendChild(btn);
    });
}

function selectColor(color, element) {
    currentColor = color;
    document.querySelectorAll('.color-btn').forEach(btn => btn.classList.remove('active'));
    element.classList.add('active');
}

// 初始化画笔大小选择器
function initSizeSelector() {
    const selector = document.getElementById('sizeSelector');
    SIZES.forEach((size, index) => {
        const btn = document.createElement('button');
        btn.className = 'size-btn' + (index === 1 ? ' active' : '');
        btn.textContent = size.name;
        btn.onclick = () => selectSize(size.value, btn);
        selector.appendChild(btn);
    });
}

function selectSize(size, element) {
    currentSize = size;
    document.querySelectorAll('.size-btn').forEach(btn => btn.classList.remove('active'));
    element.classList.add('active');
}

// 选择工具
function selectTool(tool) {
    currentTool = tool;
    document.getElementById('penBtn').classList.remove('active');
    document.getElementById('eraserBtn').classList.remove('active');

    if (tool === 'pen') {
        document.getElementById('penBtn').classList.add('active');
        document.getElementById('colorGroup').style.display = 'flex';
    } else if (tool === 'eraser') {
        document.getElementById('eraserBtn').classList.add('active');
        document.getElementById('colorGroup').style.display = 'none';
    }
}

// 保存画布状态
function saveCanvasState() {
    // 删除当前步骤之后的历史记录
    drawHistory = drawHistory.slice(0, historyStep + 1);

    // 保存当前画布状态
    const imageData = ctx.getImageData(0, 0, canvas.width, canvas.height);
    drawHistory.push(imageData);

    // 限制历史记录数量
    if (drawHistory.length > MAX_HISTORY) {
        drawHistory.shift();
    } else {
        historyStep++;
    }

    updateUndoRedoButtons();
}

// 撤销
function undo() {
    if (historyStep > 0) {
        historyStep--;
        const imageData = drawHistory[historyStep];
        ctx.putImageData(imageData, 0, 0);
        updateUndoRedoButtons();

        // 发送撤销消息
        if (isDrawer) {
            sendMessage('UNDO', { step: historyStep });
        }
    }
}

// 重做
function redo() {
    if (historyStep < drawHistory.length - 1) {
        historyStep++;
        const imageData = drawHistory[historyStep];
        ctx.putImageData(imageData, 0, 0);
        updateUndoRedoButtons();

        // 发送重做消息
        if (isDrawer) {
            sendMessage('REDO', { step: historyStep });
        }
    }
}

// 更新撤销/重做按钮状态
function updateUndoRedoButtons() {
    document.getElementById('undoBtn').disabled = historyStep <= 0;
    document.getElementById('redoBtn').disabled = historyStep >= drawHistory.length - 1;
}

// 计时器功能
function startTimer() {
    timeRemaining = GAME_TIME;
    updateTimerDisplay();
    document.getElementById('timerDisplay').style.display = 'flex';

    gameTimer = setInterval(() => {
        timeRemaining--;
        updateTimerDisplay();

        if (timeRemaining <= 10) {
            document.getElementById('timerDisplay').classList.add('warning');
            if (timeRemaining > 0) {
                sounds.tick();
            }
        }

        if (timeRemaining <= 0) {
            stopTimer();
            handleTimeOut();
        }
    }, 1000);
}

function stopTimer() {
    if (gameTimer) {
        clearInterval(gameTimer);
        gameTimer = null;
    }
    document.getElementById('timerDisplay').style.display = 'none';
    document.getElementById('timerDisplay').classList.remove('warning');
}

function updateTimerDisplay() {
    const minutes = Math.floor(timeRemaining / 60);
    const seconds = timeRemaining % 60;
    document.getElementById('timerText').textContent =
        `${minutes}:${seconds.toString().padStart(2, '0')}`;
}

function handleTimeOut() {
    showNotification('时间到！', 'warning');
    sounds.timeout();
    if (isServer) {
        sendMessage('TIMEOUT', {});
        showResult(false, null);
    }
}

// WebSocket 通信 - 简化版本，使用对等连接
function initServer() {
    document.getElementById('roleDisplay').textContent = '角色: 房主';
    document.getElementById('startBtn').style.display = 'block';

    // 显示服务器信息
    const serverInfo = document.getElementById('serverInfo');
    const serverAddress = document.getElementById('serverAddress');

    // 获取WebSocket服务器地址
    let wsAddress = 'ws://localhost:8080';

    // 如果在Android WebView中，尝试从Android获取地址
    if (typeof AndroidBridge !== 'undefined') {
        const androidAddress = AndroidBridge.getWebSocketAddress();
        if (androidAddress) {
            wsAddress = androidAddress;
        }
    }

    // 显示WebSocket服务器地址
    serverAddress.innerHTML = `
        <strong>${wsAddress}</strong><br>
        或局域网地址: <strong>ws://你的IP:8080</strong><br>
        <br>
        <div style="font-size: 0.9em; margin-top: 8px;">
        提示：在命令行运行 <code>ipconfig</code> 查看本机IP
        </div>
    `;
    serverInfo.style.display = 'block';

    hideLoading();
    updateConnectionStatus('waiting');
    showNotification('等待服务器启动...', 'info', 2000);

    // 延迟连接，等待服务器启动
    // 如果Android通知服务器就绪，会调用onServerReady提前连接
    setTimeout(() => {
        if (!ws || ws.readyState !== WebSocket.OPEN) {
            console.log('超时后尝试连接');
            connectToWebSocket(wsAddress);
        }
    }, 2000);
}

// Android调用此函数通知服务器已就绪
function onServerReady() {
    console.log('收到服务器就绪通知');

    // 获取WebSocket地址
    let wsAddress = 'ws://localhost:8080';
    if (typeof AndroidBridge !== 'undefined') {
        const androidAddress = AndroidBridge.getWebSocketAddress();
        if (androidAddress) {
            wsAddress = androidAddress;
        }
    }

    showNotification('服务器已启动，正在连接...', 'success', 1500);
    connectToWebSocket(wsAddress);
}

// 用于接收Android注入的WebSocket地址
function setWebSocketAddress(address) {
    console.log('收到Android注入的WebSocket地址:', address);
    // 如果当前未连接或连接失败，尝试重新连接
    if (!ws || ws.readyState !== WebSocket.OPEN) {
        connectToWebSocket(address);
    }
}


function initClient(serverUrl) {
    document.getElementById('roleDisplay').textContent = '角色: 玩家';

    if (!serverUrl || serverUrl === 'undefined') {
        alert('服务器地址无效！\n\n提示：H5版本需要WebSocket服务器支持。\n请先启动服务器，或使用单机测试模式。');
        hideLoading();
        return;
    }

    connectToWebSocket(serverUrl);
}

// 统一的WebSocket连接函数
let connectionAttempts = 0;
const MAX_RETRY_ATTEMPTS = 3;

function connectToWebSocket(serverUrl) {
    try {
        console.log(`尝试连接WebSocket: ${serverUrl} (第${connectionAttempts + 1}次)`);
        ws = new WebSocket(serverUrl);

        ws.onopen = () => {
            console.log('WebSocket连接成功');
            connectionAttempts = 0; // 重置重试次数
            hideLoading();
            updateConnectionStatus('connected');
            sendMessage('JOIN', { name: playerName });
            showNotification('已连接到服务器', 'success');
            sounds.connect();
        };

        ws.onmessage = async (event) => {
            let data = event.data;

            // 如果是 Blob 对象，先转换为文本
            if (data instanceof Blob) {
                data = await data.text();
            }

            try {
                handleMessage(JSON.parse(data));
            } catch (error) {
                console.error('解析消息失败:', error, '原始数据:', data);
            }
        };

        ws.onerror = (error) => {
            console.error('WebSocket错误:', error);

            // 如果是服务器模式且还有重试次数，尝试重新连接
            if (isServer && connectionAttempts < MAX_RETRY_ATTEMPTS) {
                connectionAttempts++;
                showNotification(`连接失败，${connectionAttempts}秒后重试...`, 'warning', 1500);
                setTimeout(() => {
                    connectToWebSocket(serverUrl);
                }, connectionAttempts * 1000);
            } else {
                showNotification('连接失败！请检查服务器地址', 'error');
                hideLoading();
            }
        };

        ws.onclose = () => {
            console.log('WebSocket连接关闭');
            updateConnectionStatus('disconnected');

            // 只有在已经成功连接过的情况下才显示断开消息
            if (connectionAttempts === 0) {
                showNotification('与服务器的连接已断开', 'error', 5000);
            }

            // 清除对方玩家
            players.forEach((player, id) => {
                if (id !== 'me') {
                    players.delete(id);
                }
            });
            updatePlayersList();

            // 重置JOIN回复标记
            hasRepliedToJoin = false;
            peerConnected = false;
        };
    } catch (error) {
        console.error('创建WebSocket失败:', error);
        showNotification('无效的服务器地址！', 'error');
        hideLoading();
    }
}

// 发送消息
function sendMessage(type, data) {
    if (ws && ws.readyState === WebSocket.OPEN) {
        ws.send(JSON.stringify({ type, data }));
    }
}

// 处理接收到的消息
function handleMessage(message) {
    switch (message.type) {
        case 'JOIN':
            handlePlayerJoin(message.data);
            break;
        case 'PEER_DISCONNECTED':
            handlePlayerDisconnect(message.data);
            break;
        case 'READY':
            handlePlayerReady(message.data);
            break;
        case 'START':
            handleGameStart(message.data);
            break;
        case 'DRAW':
            drawRemote(message.data);
            break;
        case 'CLEAR':
            clearCanvas();
            break;
        case 'GUESS':
            checkGuess(message.data);
            break;
        case 'RESULT':
            handleResult(message.data);
            break;
        case 'TIMEOUT':
            handleTimeOut();
            break;
        case 'UNDO':
            // 远程撤销操作（猜词者接收）
            if (!isDrawer && message.data.step < drawHistory.length) {
                historyStep = message.data.step;
                ctx.putImageData(drawHistory[historyStep], 0, 0);
            }
            break;
        case 'REDO':
            // 远程重做操作（猜词者接收）
            if (!isDrawer && message.data.step < drawHistory.length) {
                historyStep = message.data.step;
                ctx.putImageData(drawHistory[historyStep], 0, 0);
            }
            break;
    }
}

// 处理玩家加入
function handlePlayerJoin(data) {
    if (data.name) {
        // 如果是自己的 JOIN 消息，忽略（因为已经在初始化时添加了）
        if (data.name === playerName) {
            console.log('收到自己的JOIN消息，忽略');
            return;
        }

        // 检查玩家是否已经存在，避免重复添加
        const existingPlayer = players.get('peer');
        if (existingPlayer && existingPlayer.name === data.name) {
            console.log('玩家已存在，忽略重复的JOIN消息:', data.name);
            return;
        }

        // 添加其他玩家
        players.set('peer', { name: data.name, status: 'online', role: null });
        updatePlayersList();
        showNotification(`${data.name} 加入了房间`, 'success');
        peerConnected = true;

        // 如果是房主，更新状态
        if (isServer) {
            updateConnectionStatus('connected');
        }

        // 只在首次收到对方JOIN时回复一次，避免循环
        if (!hasRepliedToJoin) {
            hasRepliedToJoin = true;
            console.log('新玩家加入，回复JOIN消息');
            sendMessage('JOIN', { name: playerName });
        } else {
            console.log('已回复过JOIN，不再重复回复');
        }
    }
}

// 处理玩家断开
function handlePlayerDisconnect(data) {
    if (data.name && data.name !== playerName) {
        players.delete('peer');
        updatePlayersList();
        showNotification(`${data.name} 离开了房间`, 'warning');
        peerConnected = false;

        // 重置JOIN回复标记，允许下次新玩家加入时重新回复
        hasRepliedToJoin = false;

        // 如果是房主，恢复等待状态
        if (isServer) {
            updateConnectionStatus('waiting');
        }
    }
}

// 处理玩家准备
function handlePlayerReady(data) {
    readyPlayers.add(data.playerName);
    showNotification(`${data.playerName} 已准备`, 'success', 2000);

    // 如果是服务器，检查是否所有人都准备好了
    if (isServer && readyPlayers.size >= 2) {
        // 双方都准备好了，开始游戏
        setTimeout(() => {
            actuallyStartRound();
        }, 500);
    }
}

// 绘画功能
function startDrawing(e) {
    if (!isDrawer) return;
    isDrawing = true;
    const pos = getMousePos(e);
    ctx.beginPath();
    ctx.moveTo(pos.x, pos.y);
    sendDrawData('DOWN', pos.x, pos.y);
}

function draw(e) {
    if (!isDrawing || !isDrawer) return;
    const pos = getMousePos(e);

    // 橡皮擦使用白色
    if (currentTool === 'eraser') {
        ctx.strokeStyle = '#FFFFFF';
        ctx.lineWidth = currentSize * 2; // 橡皮擦更大
    } else {
        ctx.strokeStyle = currentColor;
        ctx.lineWidth = currentSize;
    }

    ctx.lineCap = 'round';
    ctx.lineJoin = 'round';
    ctx.lineTo(pos.x, pos.y);
    ctx.stroke();

    sendDrawData('MOVE', pos.x, pos.y);
}

function stopDrawing() {
    if (isDrawing) {
        isDrawing = false;
        ctx.beginPath();
        sendDrawData('UP', 0, 0);

        // 保存画布状态到历史记录
        saveCanvasState();
    }
}

function handleTouch(e) {
    e.preventDefault();
    const touch = e.touches[0];
    const mouseEvent = new MouseEvent(e.type === 'touchstart' ? 'mousedown' : 'mousemove', {
        clientX: touch.clientX,
        clientY: touch.clientY
    });
    canvas.dispatchEvent(mouseEvent);
}

function getMousePos(e) {
    const rect = canvas.getBoundingClientRect();
    return {
        x: e.clientX - rect.left,
        y: e.clientY - rect.top
    };
}

function sendDrawData(action, x, y) {
    const normalizedX = canvas && canvas.width ? x / canvas.width : 0;
    const normalizedY = canvas && canvas.height ? y / canvas.height : 0;

    const data = {
        action,
        x,
        y,
        normalizedX,
        normalizedY,
        color: currentTool === 'eraser' ? '#FFFFFF' : currentColor,
        size: currentTool === 'eraser' ? currentSize * 2 : currentSize,
        tool: currentTool
    };
    sendMessage('DRAW', data);
}

function drawRemote(data) {
    const { action, x, y, color, size, normalizedX, normalizedY } = data;
    const targetX = typeof normalizedX === 'number'
        ? normalizedX * canvas.width
        : x;
    const targetY = typeof normalizedY === 'number'
        ? normalizedY * canvas.height
        : y;

    if (action === 'DOWN') {
        ctx.beginPath();
        ctx.moveTo(targetX, targetY);
    } else if (action === 'MOVE') {
        ctx.strokeStyle = color;
        ctx.lineWidth = size;
        ctx.lineCap = 'round';
        ctx.lineJoin = 'round';
        ctx.lineTo(targetX, targetY);
        ctx.stroke();
    } else if (action === 'UP') {
        ctx.beginPath();
        // 保存远端最新画布状态以支持同步撤销/重做
        saveCanvasState();
    }
}

// 清空画布
function clearCanvas() {
    ctx.fillStyle = 'white';
    ctx.fillRect(0, 0, canvas.width, canvas.height);

    // 保存清除后的状态到历史记录
    saveCanvasState();

    if (isDrawer) {
        sendMessage('CLEAR', {});
    }
}

// 开始新一轮
function startNewRound() {
    if (!isServer) return;

    if (!peerConnected) {
        showNotification('请等待玩家加入！', 'warning');
        return;
    }

    // 增加轮数
    currentRound++;
    document.getElementById('currentRound').textContent = currentRound;
    document.getElementById('roundDisplay').style.display = 'block';

    // 决定本轮画家
    // 奇数轮：服务器是画家，偶数轮：客户端是画家
    isDrawer = (currentRound % 2 === 1) === serverStartsAsDrawer;

    currentWord = WORDS[Math.floor(Math.random() * WORDS.length)];

    updateRoleUI();
    clearCanvas();

    document.getElementById('startBtn').style.display = 'none';

    // 启动计时器
    startTimer();

    // 隐藏玩家列表区域
    document.getElementById('playersSection').classList.add('game-active');

    // 发送游戏开始消息，包含轮数信息
    sendMessage('START', {
        word: currentWord,
        round: currentRound,
        totalRounds: totalRounds,
        serverIsDrawer: isDrawer
    });

    if (isDrawer) {
        document.getElementById('wordDisplay').textContent = `当前词语: ${currentWord}`;
        document.getElementById('wordDisplay').style.display = 'block';
        showNotification(`第${currentRound}轮开始！你是画家`, 'success');
    } else {
        document.getElementById('wordDisplay').textContent = `请猜词语 (${currentWord.length} 个字)`;
        document.getElementById('wordDisplay').style.display = 'block';
        showNotification(`第${currentRound}轮开始！你是猜词者`, 'info');
    }

    sounds.start();
}

function handleGameStart(data) {
    currentWord = data.word;

    // 更新轮数信息
    if (data.round) {
        currentRound = data.round;
        totalRounds = data.totalRounds || 3;
        document.getElementById('currentRound').textContent = currentRound;
        document.getElementById('totalRounds').textContent = totalRounds;
        document.getElementById('roundDisplay').style.display = 'block';
    }

    // 根据服务器发送的信息决定角色（客户端角色与服务器相反）
    isDrawer = !data.serverIsDrawer;

    updateRoleUI();
    clearCanvas();

    // 启动计时器
    startTimer();

    // 隐藏玩家列表区域
    document.getElementById('playersSection').classList.add('game-active');

    if (isDrawer) {
        document.getElementById('wordDisplay').textContent = `当前词语: ${currentWord}`;
        document.getElementById('wordDisplay').style.display = 'block';
        showNotification(`第${currentRound}轮开始！你是画家`, 'success');
    } else {
        document.getElementById('wordDisplay').textContent = `请猜词语 (${currentWord.length} 个字)`;
        document.getElementById('wordDisplay').style.display = 'block';
        showNotification(`第${currentRound}轮开始！请猜词`, 'info');
    }

    sounds.start();
}

// 猜词
function submitGuess() {
    const input = document.getElementById('guessInput');
    const guess = input.value.trim();

    if (!guess) {
        alert('请输入答案！');
        return;
    }

    sendMessage('GUESS', { guess, player: playerName });
    input.value = '';
}

function checkGuess(data) {
    if (data.guess === currentWord) {
        sendMessage('RESULT', { correct: true, player: data.player });
        showResult(true, data.player);
        sounds.correct();
    } else {
        sendMessage('RESULT', { correct: false });
        sounds.wrong();
    }
}

function handleResult(data) {
    if (data.correct) {
        showResult(true, data.player);
        sounds.correct();
    } else {
        sounds.wrong();
        showNotification('猜错了，再试试！', 'warning', 2000);
    }
}

function showResult(correct, winner) {
    // 停止计时器
    stopTimer();

    const message = correct ?
        `🎉 ${winner || '对方'} 猜对了！\n词语是: ${currentWord}` :
        `⏰ 时间到！\n词语是: ${currentWord}`;

    setTimeout(() => {
        // 检查是否所有轮次已完成
        const allRoundsComplete = currentRound >= totalRounds;

        if (allRoundsComplete) {
            // 游戏全部结束，显示玩家列表
            document.getElementById('playersSection').classList.remove('game-active');

            // 游戏全部结束
            alert(message + `\n\n🎊 游戏结束！已完成全部 ${totalRounds} 轮游戏！`);

            if (isServer) {
                // 房主可以选择重新开始
                const restart = confirm('是否重新开始新的游戏？');
                if (restart) {
                    currentRound = 0;
                    document.getElementById('startBtn').style.display = 'block';
                    document.getElementById('wordDisplay').style.display = 'none';
                    clearCanvas();
                } else {
                    document.getElementById('startBtn').style.display = 'block';
                    document.getElementById('wordDisplay').style.display = 'none';
                }
            } else {
                // 客户端等待房主决定
                document.getElementById('wordDisplay').textContent = '等待房主开始新游戏...';
                document.getElementById('wordDisplay').style.display = 'block';
                clearCanvas();
            }
        } else {
            // 还有剩余轮次，显示结果后自动进入下一轮
            alert(message + `\n\n当前进度: ${currentRound}/${totalRounds} 轮\n\n准备进入下一轮...`);

            // 清空画布，准备下一轮
            clearCanvas();
            document.getElementById('wordDisplay').style.display = 'none';

            // 如果是房主，自动开始下一轮
            if (isServer) {
                setTimeout(() => {
                    startNewRound();
                }, 1500); // 1.5秒后自动开始下一轮
            } else {
                // 客户端显示等待提示
                document.getElementById('wordDisplay').textContent = '准备下一轮...';
                document.getElementById('wordDisplay').style.display = 'block';
            }
        }
    }, 100);
}

// 更新UI
function updateRoleUI() {
    const drawTools = document.getElementById('drawTools');
    const guessSection = document.getElementById('guessSection');

    // 更新自己的角色
    if (isDrawer) {
        document.getElementById('roleDisplay').textContent = '角色: 画家 🎨';
        canvas.style.cursor = 'crosshair';
        drawTools.style.display = 'flex';
        guessSection.style.display = 'none';

        // 更新玩家列表中的角色
        players.set('me', { ...players.get('me'), role: 'drawer' });
        players.forEach((player, id) => {
            if (id === 'peer') {
                players.set(id, { ...player, role: 'guesser' });
            }
        });
    } else {
        document.getElementById('roleDisplay').textContent = '角色: 猜词者 💭';
        canvas.style.cursor = 'not-allowed';
        drawTools.style.display = 'none';
        guessSection.style.display = 'block';

        // 更新玩家列表中的角色
        players.set('me', { ...players.get('me'), role: 'guesser' });
        players.forEach((player, id) => {
            if (id === 'peer') {
                players.set(id, { ...player, role: 'drawer' });
            }
        });
    }

    // 刷新玩家列表显示
    updatePlayersList();
}

// 更新连接状态
function updateConnectionStatus(status) {
    const statusEl = document.getElementById('connectionStatus');

    switch (status) {
        case 'connected':
            statusEl.textContent = '已连接';
            statusEl.className = 'status-badge connected';
            break;
        case 'waiting':
            statusEl.textContent = '等待玩家';
            statusEl.className = 'status-badge waiting';
            break;
        case 'disconnected':
            statusEl.textContent = '未连接';
            statusEl.className = 'status-badge disconnected';
            break;
        default:
            statusEl.textContent = '连接中...';
            statusEl.className = 'status-badge';
    }
}

function hideLoading() {
    document.getElementById('loading').style.display = 'none';
}

// 退出游戏
function exitGame() {
    if (confirm('确定要退出游戏吗？')) {
        if (ws) {
            ws.close();
        }
        window.location.href = 'index.html';
    }
}

// 回车提交猜词
document.addEventListener('DOMContentLoaded', () => {
    const guessInput = document.getElementById('guessInput');
    if (guessInput) {
        guessInput.addEventListener('keypress', (e) => {
            if (e.key === 'Enter') {
                submitGuess();
            }
        });

        // 简化的移动端输入法处理
        guessInput.addEventListener('focus', () => {
            document.body.classList.add('keyboard-open');
            console.log('输入框获得焦点');

            // 延迟执行，等待键盘弹出和布局调整
            setTimeout(() => {
                // 检测是否为移动设备
                const isMobile = /Android|webOS|iPhone|iPad|iPod|BlackBerry|IEMobile|Opera Mini/i.test(navigator.userAgent);

                if (isMobile) {
                    // 根据输入框位置预留顶部空间
                    const rect = guessInput.getBoundingClientRect();
                    const absoluteTop = window.pageYOffset + rect.top - 80;
                    window.scrollTo({
                        top: Math.max(absoluteTop, 0),
                        behavior: 'smooth'
                    });

                    // 移动端：滚动到输入框附近
                    guessInput.scrollIntoView({
                        behavior: 'smooth',
                        block: 'nearest',
                        inline: 'nearest'
                    });

                    // 额外的保障：如果输入框仍然被遮挡，尝试滚动窗口
                    setTimeout(() => {
                        const rectAfter = guessInput.getBoundingClientRect();
                        const viewportHeight = window.innerHeight || document.documentElement.clientHeight;

                        // 如果输入框底部超出视口
                        if (rectAfter.bottom > viewportHeight - 10) {
                            window.scrollBy({
                                top: rectAfter.bottom - viewportHeight + 30,
                                behavior: 'smooth'
                            });
                        }
                    }, 150);
                }
            }, 300);
        });

        guessInput.addEventListener('blur', () => {
            document.body.classList.remove('keyboard-open');
            console.log('输入框失去焦点');
        });

        // 监听视口大小变化（键盘弹出/收起）
        if (window.visualViewport) {
            let lastVpHeight = window.visualViewport.height;

            window.visualViewport.addEventListener('resize', () => {
                const currentVpHeight = window.visualViewport.height;
                console.log('visualViewport 高度变化:', lastVpHeight, '->', currentVpHeight);

                // 如果视口高度减小（键盘弹出），且输入框获得焦点
                if (currentVpHeight < lastVpHeight && document.activeElement === guessInput) {
                    setTimeout(() => {
                        guessInput.scrollIntoView({
                            behavior: 'smooth',
                            block: 'nearest',
                            inline: 'nearest'
                        });
                    }, 100);
                }

                lastVpHeight = currentVpHeight;
            });
        } else {
            // 降级方案：使用 window.innerHeight
            let lastHeight = window.innerHeight;

            window.addEventListener('resize', () => {
                const currentHeight = window.innerHeight;
                console.log('window 高度变化:', lastHeight, '->', currentHeight);

                if (currentHeight < lastHeight && document.activeElement === guessInput) {
                    setTimeout(() => {
                        guessInput.scrollIntoView({
                            behavior: 'smooth',
                            block: 'nearest',
                            inline: 'nearest'
                        });
                    }, 100);
                }

                lastHeight = currentHeight;
            });
        }
    }

    // 处理词库导入输入框的遮挡问题
    const importTextarea = document.getElementById('importTextarea');
    if (importTextarea) {
        importTextarea.addEventListener('focus', () => {
            setTimeout(() => {
                importTextarea.scrollIntoView({
                    behavior: 'smooth',
                    block: 'center',
                    inline: 'nearest'
                });
            }, 300);
        });
    }
});




















