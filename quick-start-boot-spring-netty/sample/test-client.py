#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
Netty Starter 示例客户端测试脚本
"""

import socket
import json
import struct
import time
import threading
import sys

class NettyTestClient:
    def __init__(self, host='localhost', port=9090):
        self.host = host
        self.port = port
        self.socket = None
        self.connected = False
        self.username = None
        
    def connect(self):
        """连接到服务器"""
        try:
            self.socket = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
            self.socket.connect((self.host, self.port))
            self.connected = True
            print(f"已连接到服务器 {self.host}:{self.port}")
            return True
        except Exception as e:
            print(f"连接失败: {e}")
            return False
    
    def disconnect(self):
        """断开连接"""
        if self.socket:
            self.socket.close()
        self.connected = False
        print("已断开连接")
    
    def send_message(self, message):
        """发送消息"""
        if not self.connected:
            print("未连接到服务器")
            return False
        
        try:
            json_str = json.dumps(message, ensure_ascii=False)
            payload = json_str.encode('utf-8')
            self.socket.sendall(struct.pack('>I', len(payload)) + payload)
            print(f"发送消息: {json_str}")
            return True
        except Exception as e:
            print(f"发送消息失败: {e}")
            return False
    
    def receive_message(self):
        """接收消息"""
        if not self.connected:
            return None
        
        try:
            header = self._recv_exact(4)
            if not header:
                return None
            length = struct.unpack('>I', header)[0]
            payload = self._recv_exact(length)
            if not payload:
                return None
            json_str = payload.decode('utf-8')
            message = json.loads(json_str)
            print(f"接收消息: {json_str}")
            return message
        except Exception as e:
            print(f"接收消息失败: {e}")
        
        return None

    def _recv_exact(self, size):
        """按 JSON 协议长度帧读取指定字节数"""
        chunks = bytearray()
        while len(chunks) < size:
            chunk = self.socket.recv(size - len(chunks))
            if not chunk:
                return None
            chunks.extend(chunk)
        return bytes(chunks)
    
    def login(self, username, password):
        """用户登录"""
        message = {
            "messageType": "login",
            "messageId": f"login-{int(time.time() * 1000)}",
            "timestamp": int(time.time() * 1000),
            "username": username,
            "password": password,
            "clientType": "python",
            "clientVersion": "1.0.0"
        }
        
        if self.send_message(message):
            self.username = username
            return True
        return False
    
    def send_chat(self, content, target_user=None):
        """发送聊天消息"""
        if not self.username:
            print("请先登录")
            return False
        
        message = {
            "messageType": "chat",
            "messageId": f"chat-{int(time.time() * 1000)}",
            "timestamp": int(time.time() * 1000),
            "username": self.username,
            "content": content
        }
        
        if target_user:
            message["targetUser"] = target_user
            message["type"] = "private"
        
        return self.send_message(message)
    
    def send_heartbeat(self, client_id=None):
        """发送心跳消息"""
        if not client_id:
            client_id = f"client-{self.username or 'anonymous'}"
        
        message = {
            "messageType": "heartbeat",
            "messageId": f"hb-{int(time.time() * 1000)}",
            "timestamp": int(time.time() * 1000),
            "clientId": client_id,
            "version": "1.0.0",
            "status": "alive"
        }
        
        return self.send_message(message)
    
    def start_receive_thread(self):
        """启动接收消息线程"""
        def receive_loop():
            while self.connected:
                try:
                    message = self.receive_message()
                    if message is None:
                        break
                except:
                    break
            print("接收线程已停止")
        
        thread = threading.Thread(target=receive_loop, daemon=True)
        thread.start()
        return thread

def main():
    print("Netty Starter 示例客户端")
    print("=" * 50)
    
    # 创建客户端
    client = NettyTestClient()
    
    # 连接到服务器
    if not client.connect():
        sys.exit(1)
    
    # 启动接收线程
    client.start_receive_thread()
    
    try:
        while True:
            print("\n可用命令:")
            print("1. login <username> <password> - 用户登录")
            print("2. chat <content> - 发送群聊消息")
            print("3. private <target_user> <content> - 发送私聊消息")
            print("4. heartbeat - 发送心跳")
            print("5. quit - 退出")
            
            command = input("\n请输入命令: ").strip()
            
            if command == "quit":
                break
            elif command.startswith("login "):
                parts = command.split(" ", 2)
                if len(parts) >= 3:
                    username, password = parts[1], parts[2]
                    client.login(username, password)
                else:
                    print("用法: login <username> <password>")
            elif command.startswith("chat "):
                content = command[5:]
                if content:
                    client.send_chat(content)
                else:
                    print("用法: chat <content>")
            elif command.startswith("private "):
                parts = command.split(" ", 2)
                if len(parts) >= 3:
                    target_user, content = parts[1], parts[2]
                    client.send_chat(content, target_user)
                else:
                    print("用法: private <target_user> <content>")
            elif command == "heartbeat":
                client.send_heartbeat()
            else:
                print("未知命令")
    
    except KeyboardInterrupt:
        print("\n用户中断")
    finally:
        client.disconnect()

if __name__ == "__main__":
    main() 
