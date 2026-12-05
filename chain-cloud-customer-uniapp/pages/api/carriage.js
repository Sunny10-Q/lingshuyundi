import {
	request
} from "../../utils/request.js"

// 计算运费
export const computeCarriage = (params) => {
	console.log('computeCarriage called with params:', params);
	return request({
		url: `/carriage/compute`,
		method: 'POST',
		params,
		isFormData: true // 使用application/x-www-form-urlencoded格式
	}).then(res => {
		console.log('computeCarriage received response:', res);
		return res;
	});
}