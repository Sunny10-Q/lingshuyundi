import {
    baseUrl,
    notToLoginApiUrl
} from './env'
import {
    resetToken
} from '@/pages/api/login.js'

let refreshPromise = null

/**
 * 请求函数 - 统一处理API请求
 * @param {Object} options 请求配置
 * @param {string} options.url - 请求地址
 * @param {Object} options.params - 请求参数
 * @param {string} options.method - 请求方式
 * @param {boolean} options.isFormData - 是否表单格式
 * @returns {Promise} 请求结果
 */
export function request({
                            url = '',
                            params = {},
                            method = 'GET',
                            isFormData = false
                        }) {
    // 获取token（短令牌）
    const token = uni.getStorageSync('token')
    // 获取长令牌
    const refreshToken = uni.getStorageSync('refreshToken')

    /**
     * 创建请求头
     */
    const createHeader = (isRefresh = false) => {
        const currentToken = uni.getStorageSync('token')
        const currentRefreshToken = uni.getStorageSync('refreshToken')
        const baseHeader = {
            'Access-Control-Allow-Origin': '*',
            'Content-Type': isRefresh ? 'application/json;charset=UTF-8' :
                (isFormData ? 'application/x-www-form-urlencoded' : 'application/json;charset=UTF-8')
        }

        if (isRefresh) {
            return {
                ...baseHeader,
                'refresh_token': currentRefreshToken
            }
        }

        return {
            ...baseHeader,
            'access_token': currentToken
        }
    }

    /**
     * 格式化请求数据
     */
    const formatRequestData = (data) => {
        if (isFormData && method.toUpperCase() !== 'GET') {
            return Object.keys(data).map(key =>
                encodeURIComponent(key) + '=' + encodeURIComponent(data[key])
            ).join('&')
        }
        return data
    }

    const header = createHeader()
    const refreshHeader = createHeader(true)
    const requestData = formatRequestData(params)

    console.log(url, 'url')

    const requestRes = new Promise((resolve, reject) => {
        uni.request({
            timeout: 20000,
            url: baseUrl + url,
            data: requestData,
            header: url === '/user/refresh' ? refreshHeader : header,
            method: method,
            success: (res) => {
                const {data} = res
                if (data.code == 0 || data.code == 200) {
                    resolve(res.data)
                } else {
                    console.log('Main request - Error response:', data)
                    // 对于业务错误，直接返回错误数据，让组件处理
                    if (data.code === 1 || (data.statusCode && data.statusCode !== 200)) {
                        resolve(res.data)
                    } else {
                        handleError(res, resolve, url, params, method, isFormData)
                    }
                }
            },
            fail: (err) => {
                const error = {
                    data: {
                        msg: err.data
                    }
                }
                reject(error)
            }
        })
    })
    const handleError = (error, resolve, url, params, method, isFormData) => {
        const errorCode = error.statusCode
        if (errorCode === 401) {
            if (token && refreshToken) {
                if (!refreshPromise) {
                    refreshPromise = resetToken().finally(() => {
                        refreshPromise = null
                    })
                }
                refreshPromise.then((res) => {
                    console.log(res, 'resetToken')
                    if (res.code === 200) {
                        uni.setStorageSync('token', res.data.accessToken)
                        uni.setStorageSync('refreshToken', res.data.refreshToken)
                        // 当重新刷新短token的时候，重新执行上一个401的接口，保证页面的无感正常交互
                        const newHeader = createHeader()
                        // 使用已封装的数据格式化函数
                        const retryRequestData = formatRequestData(params)
                        uni.request({
                            url: baseUrl + url,
                            data: retryRequestData,
                            header: newHeader,
                            method: method,
                            success: (res) => {
                                const {
                                    data
                                } = res
                                if (data.code === 0 || data.code === 200) {
                                    resolve(res.data)
                                } else {
                                    console.log('Request utility - Error response:', data)
                                    resolve(res.data)
                                }
                            },
                            fail: (err) => {
                                const error = {
                                    data: {
                                        msg: err.data
                                    }
                                }
                                reject(error)
                            }
                        })
                    } else if (res.code === 1) {
                        console.log(1, res)
                        uni.removeStorageSync('token')
                        uni.removeStorageSync('refreshToken')
                        uni.showToast({
                            title: res.msg || '刷新token失败，请重新登录.',
                            icon: "none",
                            duration: 1000,
                            success: () => {
                                setTimeout(() => {
                                    uni.navigateTo({
                                        url: '/pages/login/index'
                                    })
                                }, 2000)
                            },
                            fail: () => {
                            }
                        })
                        resolve({ code: 1, msg: res.msg || '登录已过期，请重新登录' })
                    }
                }).catch((err) => {
                    uni.showToast({
                        title: '网络异常',
                        duration: 2000,
                        icon: 'none'
                    })
                })
            } else {
                uni.removeStorageSync('token')
                uni.removeStorageSync('refreshToken')
                uni.showToast({
                    title: '请重新登录',
                    icon: "none",
                    duration: 1000,
                    success: () => {
                        setTimeout(() => {
                            uni.navigateTo({
                                url: '/pages/login/index'
                            })
                        }, 2000)
                    },
                    fail: () => {
                    }
                })
                resolve({ code: 1, msg: '登录已过期，请重新登录' })
            }
        } else if (errorCode === 500) {
            if (uni.getStorageSync("token") == "") {
                uni.showToast({
                    title: "请先登录",
                    icon: "none",
                    duration: 2000,
                    success: () => {
                    },
                    fail: () => {
                    }
                })
            } else {
                uni.showToast({
                    title: error.data.error.message + "",
                    icon: "none",
                    duration: 3000
                })
            }
        } else {
            resolve(error)
        }
    }
    return requestRes
}
