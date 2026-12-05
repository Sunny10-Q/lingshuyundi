<template>
	<!-- 头部导航栏 -->
	<nav-bar title='AI算运费' :handleToLink="handleToLink"></nav-bar>
	<view class="ai-calc" v-if="netStatus">
		<!-- 查询信息填写 -->
		<view class="query-box">
			<view class="left">
				<view class="send">查</view>
			</view>
			<view class="right">
				<view class="query-info">
					<view class="query-title" @click="focusInput">
						<view class="query-sub-title">
							AI智能算运费
						</view>
						<view class="query-desc">
							请输入起点、终点、重量、体积等信息进行计算
						</view>
					</view>
				</view>
			</view>
		</view>

		<!-- 查询表单 -->
		<view class="send-form">
			<view class="form-box">
				<!-- 查询输入 -->
				<view class="query-input">
					<view class="left">
						<view class="label">查询信息</view>
						<view class="required"></view>
					</view>
					<view class="right">
						<input
							v-model="queryText"
							class="input"
							placeholder="例如：上海到杭州，2kg"
							placeholder-class="placeholder"
							@input="handleInput"
						/>
					</view>
				</view>
				<!-- 查询按钮 -->
				<view class="query-btn-box">
					<view class="btn" :class="isCanQuery?'active':''" @click="handleQuery">
						{{isLoading ? '查询中...' : '查询运费'}}
					</view>
				</view>
			</view>
		</view>

		<!-- 结果展示区域 -->
		<view v-if="hasResult" class="result-section">
			<view class="result-card">
				<view class="result-header">
					<text class="result-title">运费计算结果</text>
				</view>

				<view class="result-content">
					<!-- 运费金额 - 重点突出 -->
					<view class="amount-item">
						<text class="amount-label">预估运费</text>
						<text class="amount-value">¥{{ expense }}</text>
					</view>

					<!-- 其他信息 -->
					<view class="info-grid">
						<view class="info-item">
							<text class="info-label">计费重量</text>
							<text class="info-value">{{ computeWeight }}kg</text>
						</view>
						<view class="info-item">
							<text class="info-label">首重</text>
							<text class="info-value">¥{{ firstWeight }}</text>
						</view>
						<view class="info-item">
							<text class="info-label">续重</text>
							<text class="info-value">¥{{ continuousWeight }}</text>
						</view>
						<view class="info-item">
							<text class="info-label">轻抛系数</text>
							<text class="info-value">{{ lightThrowingCoefficient }}</text>
						</view>
					</view>

					<!-- 说明信息 -->
					<view class="info-desc" v-if="info">
						<text class="desc-text">{{ info }}</text>
					</view>
				</view>
			</view>
		</view>

		<!-- loading 弹窗 -->
		<view v-if="isLoading" class="loading-mask">
			<view class="loading-content">
				<view class="loading-spinner"></view>
				<text class="loading-text">正在计算运费...</text>
			</view>
		</view>
	</view>
	<!-- 断网显示的页面 -->
	<net-fail v-else :handleToRefresh="handleToRefresh"></net-fail>
</template>

<script>
import { computeCarriage } from '@/pages/api/carriage';

export default {
  data() {
    return {
      queryText: '',
      isLoading: false,
      hasResult: false,
      expense: '0.00',
      computeWeight: '0.00',
      continuousWeight: '0.00',
      firstWeight: '0.00',
      lightThrowingCoefficient: '0',
      info: '',
      netStatus: true
    };
  },
  computed: {
    isCanQuery() {
      return this.queryText && this.queryText.trim() !== '' && !this.isLoading;
    }
  },

  methods: {
    handleInput() {
      // 输入时清除之前的错误状态
      if (this.errorMsg) {
        this.errorMsg = '';
      }
    },

    // 验证输入
    validateInput() {
      if (!this.queryText || this.queryText.trim() === '') {
        uni.showToast({
          title: '请输入运费查询内容',
          icon: 'none',
          duration: 2000
        });
        return false;
      }
      return true;
    },

    // 查询运费
    async handleQuery() {
      if (!this.validateInput()) {
        return;
      }

      // 防止重复点击
      if (this.isLoading) {
        return;
      }

      this.isLoading = true;

      try {
        const params = {
          question: this.queryText.trim()
        };

        // 使用封装的API函数发送请求
        const res = await computeCarriage(params);

        console.log('Full response from API:', res);
        console.log('Response type:', typeof res);
        console.log('Response code:', res ? res.code : 'no code');
        console.log('Response msg:', res ? res.msg : 'no msg');

        // 请求成功
        if (res && (res.code === 200 || res.code === 0)) {
          this.handleQuerySuccess(res.data);
        } else {
          console.log('Going to error handler with res:', res);
          let errorMsg = '查询失败，请稍后重试';
          if (res && typeof res === 'object') {
            errorMsg = res.msg || res.message || '查询失败，请稍后重试';
          }
          console.log('Final error message:', errorMsg);
          this.handleQueryError(errorMsg);
        }
      } catch (error) {
        console.error('请求异常:', error);
        this.handleQueryError(error.msg || '查询失败，请稍后重试');
      } finally {
        this.isLoading = false;
      }
    },

    // 查询成功处理
    handleQuerySuccess(data) {
      this.hasResult = true;
      this.expense = data.expense ? data.expense.toFixed(2) : '0.00';
      this.computeWeight = data.computeWeight ? data.computeWeight.toFixed(2) : '0.00';
      this.continuousWeight = data.continuousWeight ? data.continuousWeight.toFixed(2) : '0.00';
      this.firstWeight = data.firstWeight ? data.firstWeight.toFixed(2) : '0.00';
      this.lightThrowingCoefficient = data.lightThrowingCoefficient || '0';
      this.info = data.info || '';
    },

// 查询失败处理
    handleQueryError(errorMsg) {
      console.log('handleQueryError called with:', errorMsg, 'type:', typeof errorMsg);
      this.hasResult = false;
      uni.showToast({
        title: errorMsg,
        icon: 'none',
        duration: 3000
      });
    },

    // 返回上一页
    handleToLink() {
      uni.navigateBack({
        delta: 1
      });
    },

    // 聚焦输入框
    focusInput() {
      // 可以在这里添加聚焦逻辑，如果需要的话
    },

    // 处理网络刷新
    handleToRefresh() {
      uni.redirectTo({
        url: '/pages/ai/carriage/index'
      });
    }
  },

  onLoad() {
    // 页面加载时的初始化
    this.hasResult = false;
  }
};
</script>

<style lang="scss" scoped>
@import '@/styles/theme.scss';

.ai-calc{
	background-color: #F3F5F9 !important;
	padding: 20rpx;
	min-height: 100vh;
}

.query-box{
	background: #FFFFFF;
	border-radius: 20rpx;
	display: flex;
	padding: 42rpx 28rpx;
	.left{
		margin-right: 20rpx;
		.send{
			width: 40rpx;
			height: 40rpx;
			border-radius: 50%;
			text-align: center;
			line-height: 40rpx;
			font-size: 24rpx;
			background: #000000;
			color: white;
		}
	}
	.right{
		width: 100%;
		.query-info{
			.send-title{
				max-width: 490rpx;
				height: 100%;
			}
			.query-sub-title{
				color: #151515;
				font-size: 32rpx;
				margin-bottom: 6rpx;
				font-weight: bold;
			}
			.query-desc{
				color: #888888;
				font-size: 24rpx;
			}
		}
	}
}

.send-form{
	width: 100%;
	border-radius: 20rpx;
	margin-top: 40rpx;

	.form-box{
		background-color: #FFFFFF;
		padding: 0 36rpx 0 28rpx;
		border-radius: 20rpx;
		.query-input{
			display: flex;
			align-items: center;
			justify-content: space-between;
			height: 96rpx;
			border-bottom: 2rpx solid #F4F4F4;
			.left{
				display: flex;
				align-items: center;
				.label{
					font-size: 26rpx;
					color:#151515 ;
					font-weight: bold;
				}
				.required{
					margin-left: 12rpx;
					width: 62rpx;
					height: 30rpx;
					background-repeat: no-repeat;
					background-size: contain;
					background-image: url('../../../static/required.png');
				}
			}
			.right{
				.input{
					width: 400rpx;
					height: 60rpx;
					background: #f7f7f7;
					border-radius: 12rpx;
					padding: 0 24rpx;
					font-size: 26rpx;
					border: 2rpx solid transparent;
					&:focus {
						border-color: #e94739;
					}
				}
				.placeholder{
					color: #c0c0c0;
				}
			}
		}

		.query-btn-box{
			padding: 40rpx 0;
			.btn{
				width: 100%;
				height: 88rpx;
				background-color: #CCCCCC;
				border-radius: 44rpx;
				text-align: center;
				line-height: 88rpx;
				color: white;
				font-size: 32rpx;
				font-weight: bold;
			}
			.btn.active{
				background-color:#E84134 ;
			}
		}
	}
}

.result-section {
	margin-top: 40rpx;
	.result-card {
		background: #ffffff;
		border-radius: 20rpx;
		overflow: hidden;
		.result-header {
			background: linear-gradient(135deg, #e94739 0%, #ff6b5f 100%);
			padding: 30rpx;
			text-align: center;

			.result-title {
				font-size: 32rpx;
				font-weight: bold;
				color: #ffffff;
			}
		}

		.result-content {
			padding: 40rpx;

			.amount-item {
				text-align: center;
				margin-bottom: 40rpx;
				padding: 30rpx;
				background: #fef5f5;
				border-radius: 16rpx;

				.amount-label {
					display: block;
					font-size: 26rpx;
					color: #878787;
					margin-bottom: 16rpx;
				}

				.amount-value {
					display: block;
					font-size: 64rpx;
					font-weight: bold;
					color: #e94739;
				}
			}

			.info-grid {
				display: grid;
				grid-template-columns: repeat(2, 1fr);
				gap: 30rpx;
				margin-bottom: 40rpx;

				.info-item {
					background: #f9f9f9;
					padding: 24rpx;
					border-radius: 12rpx;
					text-align: center;

					.info-label {
						display: block;
						font-size: 24rpx;
						color: #878787;
						margin-bottom: 12rpx;
					}

					.info-value {
						display: block;
						font-size: 32rpx;
						font-weight: bold;
						color: #151515;
					}
				}
			}

			.info-desc {
				background: #f0f7ff;
				padding: 24rpx;
				border-radius: 12rpx;
				border-left: 6rpx solid #4a90e2;

				.desc-text {
					font-size: 26rpx;
					color: #4a90e2;
					line-height: 1.6;
				}
			}
		}
	}
}


.loading-mask {
	position: fixed;
	top: 0;
	left: 0;
	right: 0;
	bottom: 0;
	background: rgba(0, 0, 0, 0.6);
	display: flex;
	align-items: center;
	justify-content: center;
	z-index: 9999;

	.loading-content {
		background: #ffffff;
		border-radius: 24rpx;
		padding: 60rpx;
		text-align: center;

		.loading-spinner {
			width: 80rpx;
			height: 80rpx;
			border: 6rpx solid #f3f3f3;
			border-top: 6rpx solid #e94739;
			border-radius: 50%;
			animation: spin 1s linear infinite;
			margin: 0 auto 32rpx;
		}

		.loading-text {
			font-size: 28rpx;
			color: #151515;
		}
	}
}

@keyframes spin {
	0% {
		transform: rotate(0deg);
	}
	100% {
		transform: rotate(360deg);
	}
}

</style>