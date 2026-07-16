{{- define "quick-rocketmq.fullname" -}}{{ printf "%s-quick-rocketmq" .Release.Name | trunc 63 | trimSuffix "-" }}{{- end -}}
{{- define "quick-rocketmq.labels" -}}
app.kubernetes.io/name: quick-rocketmq-cluster
app.kubernetes.io/instance: {{ .Release.Name }}
app.kubernetes.io/version: {{ .Chart.AppVersion | quote }}
{{- end -}}
