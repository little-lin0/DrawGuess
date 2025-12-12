// 词库管理 JavaScript

// 默认词库
const DEFAULT_WORDS = [
    '苹果', '香蕉', '橙子', '西瓜', '葡萄',
    '猫', '狗', '兔子', '老虎', '熊猫',
    '太阳', '月亮', '星星', '彩虹', '云朵',
    '汽车', '飞机', '火车', '轮船', '自行车',
    '书本', '铅笔', '橡皮', '尺子', '剪刀',
    '房子', '树', '花', '草', '山',
    '笑脸', '哭脸', '爱心', '星形', '圆形'
];

// 当前词库
let wordBank = [];
let modalCallback = null;

// 页面加载时初始化
window.onload = function() {
    loadWordBank();
    updateUI();
};

// 从localStorage加载词库
function loadWordBank() {
    const saved = localStorage.getItem('customWords');
    if (saved) {
        try {
            wordBank = JSON.parse(saved);
        } catch (e) {
            console.error('加载词库失败:', e);
            wordBank = [...DEFAULT_WORDS];
        }
    }

    if (!wordBank || wordBank.length === 0) {
        wordBank = [...DEFAULT_WORDS];
        saveWordBank();
    }
}

// 保存词库到localStorage
function saveWordBank() {
    try {
        localStorage.setItem('customWords', JSON.stringify(wordBank));
        updateUI();
    } catch (e) {
        console.error('保存词库失败:', e);
        showNotification('保存失败：' + e.message, 'error');
    }
}

// 更新UI
function updateUI() {
    // 更新统计信息
    const totalWords = wordBank.length;
    const customWordsCount = totalWords - DEFAULT_WORDS.filter(w => wordBank.includes(w)).length;

    document.getElementById('wordCount').textContent = totalWords + ' 个词语';
    document.getElementById('totalWords').textContent = totalWords;
    document.getElementById('customWords').textContent = Math.max(0, customWordsCount);

    // 更新词语列表
    const wordList = document.getElementById('wordList');
    const emptyState = document.getElementById('emptyState');

    if (wordBank.length === 0) {
        wordList.style.display = 'none';
        emptyState.style.display = 'block';
    } else {
        wordList.style.display = 'flex';
        emptyState.style.display = 'none';

        wordList.innerHTML = '';
        wordBank.forEach((word, index) => {
            const tag = document.createElement('div');
            tag.className = 'word-tag';
            tag.innerHTML = `
                <span>${word}</span>
                <button class="delete-btn" onclick="deleteWord(${index})" title="删除">×</button>
            `;
            wordList.appendChild(tag);
        });
    }
}

// 显示导入区域
function showImportArea() {
    document.getElementById('importSection').style.display = 'block';
    document.getElementById('importTextarea').focus();
}

// 隐藏导入区域
function hideImportArea() {
    document.getElementById('importSection').style.display = 'none';
    document.getElementById('importTextarea').value = '';
}

// 确认导入
function confirmImport() {
    const textarea = document.getElementById('importTextarea');
    const text = textarea.value.trim();

    if (!text) {
        showNotification('请输入要导入的词语', 'warning');
        return;
    }

    // 使用多种分隔符分割
    const words = text.split(/[,，;；\n\r]+/)
        .map(w => w.trim())
        .filter(w => w.length > 0);

    if (words.length === 0) {
        showNotification('没有找到有效的词语', 'warning');
        return;
    }

    // 过滤掉过长的词语和重复的词语
    let addedCount = 0;
    let skippedCount = 0;

    words.forEach(word => {
        if (word.length > 10) {
            skippedCount++;
            return;
        }

        if (!wordBank.includes(word)) {
            wordBank.push(word);
            addedCount++;
        } else {
            skippedCount++;
        }
    });

    if (addedCount > 0) {
        saveWordBank();
        hideImportArea();

        let message = `成功导入 ${addedCount} 个词语`;
        if (skippedCount > 0) {
            message += `，跳过 ${skippedCount} 个（重复或过长）`;
        }
        showNotification(message, 'success');
    } else {
        showNotification('没有新词语被导入', 'warning');
    }
}

// 导出词库
function exportWords() {
    if (wordBank.length === 0) {
        showNotification('词库为空，无法导出', 'warning');
        return;
    }

    const text = wordBank.join('\n');

    // 尝试复制到剪贴板
    if (navigator.clipboard && navigator.clipboard.writeText) {
        navigator.clipboard.writeText(text).then(() => {
            showNotification(`已复制 ${wordBank.length} 个词语到剪贴板`, 'success');
        }).catch(err => {
            // 降级方案：显示在对话框中
            showExportModal(text);
        });
    } else {
        // 降级方案：显示在对话框中
        showExportModal(text);
    }
}

// 显示导出对话框
function showExportModal(text) {
    const modal = document.getElementById('confirmModal');
    const title = document.getElementById('modalTitle');
    const content = document.getElementById('modalText');
    const confirmBtn = document.getElementById('modalConfirmBtn');

    title.textContent = '导出词库';
    content.innerHTML = `
        <div style="margin-bottom: 10px;">共 ${wordBank.length} 个词语：</div>
        <textarea readonly style="width: 100%; height: 200px; padding: 10px; border: 1px solid #ddd; border-radius: 5px; font-family: inherit;">${text}</textarea>
        <div style="margin-top: 10px; font-size: 0.9em; color: #999;">请手动复制上面的内容</div>
    `;
    confirmBtn.textContent = '关闭';
    confirmBtn.className = 'modal-btn confirm';

    modalCallback = () => {
        closeModal();
    };

    modal.classList.add('show');
}

// 恢复默认词库
function resetToDefault() {
    const modal = document.getElementById('confirmModal');
    const title = document.getElementById('modalTitle');
    const content = document.getElementById('modalText');
    const confirmBtn = document.getElementById('modalConfirmBtn');

    title.textContent = '确认恢复';
    content.textContent = `确定要恢复到默认词库吗？\n\n当前词库（${wordBank.length}个词语）将被覆盖为默认的${DEFAULT_WORDS.length}个词语。`;
    confirmBtn.textContent = '确定恢复';
    confirmBtn.className = 'modal-btn confirm';

    modalCallback = () => {
        wordBank = [...DEFAULT_WORDS];
        saveWordBank();
        closeModal();
        showNotification('已恢复默认词库', 'success');
    };

    modal.classList.add('show');
}

// 清空词库
function clearAllWords() {
    const modal = document.getElementById('confirmModal');
    const title = document.getElementById('modalTitle');
    const content = document.getElementById('modalText');
    const confirmBtn = document.getElementById('modalConfirmBtn');

    title.textContent = '确认清空';
    content.textContent = `确定要清空词库吗？\n\n当前的 ${wordBank.length} 个词语将全部删除，此操作不可恢复。`;
    confirmBtn.textContent = '确定清空';
    confirmBtn.className = 'modal-btn danger';

    modalCallback = () => {
        wordBank = [];
        saveWordBank();
        closeModal();
        showNotification('词库已清空', 'success');
    };

    modal.classList.add('show');
}

// 删除单个词语
function deleteWord(index) {
    const word = wordBank[index];

    const modal = document.getElementById('confirmModal');
    const title = document.getElementById('modalTitle');
    const content = document.getElementById('modalText');
    const confirmBtn = document.getElementById('modalConfirmBtn');

    title.textContent = '确认删除';
    content.textContent = `确定要删除词语 "${word}" 吗？`;
    confirmBtn.textContent = '确定删除';
    confirmBtn.className = 'modal-btn danger';

    modalCallback = () => {
        wordBank.splice(index, 1);
        saveWordBank();
        closeModal();
        showNotification(`已删除 "${word}"`, 'success');
    };

    modal.classList.add('show');
}

// 关闭对话框
function closeModal() {
    document.getElementById('confirmModal').classList.remove('show');
    modalCallback = null;
}

// 确认对话框操作
function confirmModalAction() {
    if (modalCallback) {
        modalCallback();
    }
}

// 显示通知
function showNotification(message, type = 'success') {
    const notification = document.getElementById('notification');
    const icon = document.getElementById('notificationIcon');
    const text = document.getElementById('notificationText');

    // 设置图标
    const icons = {
        success: '✓',
        error: '✕',
        warning: '⚠'
    };

    icon.textContent = icons[type] || icons.success;
    text.textContent = message;

    // 移除旧的类名
    notification.classList.remove('success', 'error', 'warning');
    // 添加新的类名
    notification.classList.add(type, 'show');

    // 3秒后自动隐藏
    setTimeout(() => {
        notification.classList.remove('show');
    }, 3000);
}

// 返回上一页
function goBack() {
    // 检查是否有来源页面
    if (document.referrer && document.referrer.includes('index.html')) {
        window.location.href = 'index.html';
    } else if (document.referrer && document.referrer.includes('game.html')) {
        window.history.back();
    } else {
        // 默认返回首页
        window.location.href = 'index.html';
    }
}

// 点击对话框外部关闭
document.getElementById('confirmModal').addEventListener('click', function(e) {
    if (e.target === this) {
        closeModal();
    }
});

// ESC键关闭对话框
document.addEventListener('keydown', function(e) {
    if (e.key === 'Escape') {
        closeModal();
        hideImportArea();
    }
});
