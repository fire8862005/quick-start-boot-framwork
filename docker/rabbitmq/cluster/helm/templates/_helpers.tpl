{{- define "quick-rabbitmq.fullname" -}}{{ printf "%s-quick-rabbitmq-cluster" .Release.Name | trunc 63 | trimSuffix "-" }}{{- end -}}
{{- define "quick-rabbitmq.labels" -}}
app.kubernetes.io/name: quick-rabbitmq-cluster
app.kubernetes.io/instance: {{ .Release.Name }}
app.kubernetes.io/version: {{ .Chart.AppVersion | quote }}
{{- end -}}
